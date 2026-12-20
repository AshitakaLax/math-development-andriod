package com.ashitakalax.mathsprint.ui.topics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.PlayLevels
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.practice.Mastery
import com.ashitakalax.mathsprint.domain.repository.LevelProgress
import com.ashitakalax.mathsprint.domain.repository.LevelRepository
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.session.TopicText
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.domain.usecase.topicTrack
import com.ashitakalax.mathsprint.ui.LocalAppSettings
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ChoiceChip
import com.ashitakalax.mathsprint.ui.components.ChoiceRow
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.MinTouch
import com.ashitakalax.mathsprint.ui.components.ModeCard
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.components.StarRow
import com.ashitakalax.mathsprint.ui.components.contentColorFor
import com.ashitakalax.mathsprint.ui.navigation.GameRoute
import com.ashitakalax.mathsprint.ui.navigation.LevelMapRoute
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.topicColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Composable
fun topicName(topic: Topic): String = UiText.of(TopicText.name(topic)).asString()

@Composable
fun difficultyName(d: Difficulty): String = stringResource(
    when (d) {
        Difficulty.BEGINNER -> R.string.difficulty_beginner
        Difficulty.ELEMENTARY -> R.string.difficulty_elementary
        Difficulty.INTERMEDIATE -> R.string.difficulty_intermediate
        Difficulty.ADVANCED -> R.string.difficulty_advanced
    },
)

@Composable
fun difficultyDescription(d: Difficulty): String = stringResource(
    when (d) {
        Difficulty.BEGINNER -> R.string.difficulty_beginner_desc
        Difficulty.ELEMENTARY -> R.string.difficulty_elementary_desc
        Difficulty.INTERMEDIATE -> R.string.difficulty_intermediate_desc
        Difficulty.ADVANCED -> R.string.difficulty_advanced_desc
    },
)

data class TopicSummary(val stars: Int, val masteryPercent: Int)

@HiltViewModel
class TopicsViewModel @Inject constructor(
    settings: SettingsRepository,
    levels: LevelRepository,
    progress: ProgressRepository,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val summaries: StateFlow<Map<Topic, TopicSummary>> = settings.settings.map { it.activeProfileId }.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf(emptyMap())
        combine(levels.allProgress(id), progress.factStatsFlow(id, "")) { lv, facts ->
            Topic.entries.associateWith { t ->
                val stars = lv.filter { it.track == topicTrack(t.name) }.sumOf { it.stars }
                val mine = facts.filter { it.factKey.startsWith(t.factPrefix) }
                val mastery = if (mine.isEmpty()) 0 else mine.sumOf { it.masteryLevel } * 100 / (mine.size * Mastery.MAX_LEVEL)
                TopicSummary(stars, mastery)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@Composable
fun TopicsScreen(mode: GameMode, onTopic: (Topic) -> Unit, onBack: () -> Unit, vm: TopicsViewModel = hiltViewModel()) {
    val summaries by vm.summaries.collectAsStateWithLifecycle()
    val title = when (mode) {
        GameMode.LEARN -> stringResource(R.string.mode_learn)
        GameMode.PLAY -> stringResource(R.string.mode_play)
        GameMode.PRACTICE -> stringResource(R.string.mode_practice)
        else -> stringResource(R.string.mode_quiz)
    } + " · " + stringResource(R.string.pick_topic)
    ScreenScaffold(title, onBack) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(300.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(Topic.entries) { t ->
                val s = summaries[t]
                val subtitle = when (mode) {
                    GameMode.PLAY -> "★ ${s?.stars ?: 0} / ${PlayLevels.COUNT * 3}"
                    else -> stringResource(R.string.mastery_percent, s?.masteryPercent ?: 0)
                }
                ModeCard(t.emoji, topicName(t), subtitle, topicColor(t), { onTopic(t) })
            }
        }
    }
}

/** Options for practice or a quiz on one topic, then Start. */
@Composable
fun SetupScreen(mode: GameMode, topic: Topic, onStart: (GameRoute) -> Unit, onBack: () -> Unit) {
    val settings = LocalAppSettings.current
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.ELEMENTARY) }
    var count by rememberSaveable { mutableIntStateOf(10) }
    var table by rememberSaveable { mutableIntStateOf(0) }
    var ordered by rememberSaveable { mutableStateOf(false) }
    val tables = topic == Topic.MULTIPLICATION || topic == Topic.DIVISION
    val title = stringResource(if (mode == GameMode.QUIZ) R.string.quiz_setup else R.string.practice_setup, topicName(topic))
    ScreenScaffold(title, onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionTitle(stringResource(R.string.difficulty))
            Difficulty.entries.forEach { d ->
                DifficultyOption(d, d == difficulty, topicColor(topic)) { difficulty = d }
                Spacer(Modifier.height(8.dp))
            }
            if (mode == GameMode.QUIZ) {
                SectionTitle(stringResource(R.string.question_count))
                ChoiceRow(listOf(10, 15, 20), count, { "$it" }, { count = it })
            }
            if (mode == GameMode.PRACTICE && tables) {
                SectionTitle(stringResource(R.string.focus_table))
                val max = if (settings.largeTables) 20 else 12
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.focus_none), table == 0, { table = 0 }, Modifier.size(width = 88.dp, height = MinTouch))
                    (1..max).forEach { n -> ChoiceChip("$n", table == n, { table = n }, Modifier.size(MinTouch)) }
                }
                if (table != 0) {
                    Spacer(Modifier.height(12.dp))
                    ChoiceRow(listOf(true, false), ordered, { if (it) stringResource(R.string.study_in_order) else stringResource(R.string.study_shuffled) }, { ordered = it })
                }
            }
            Spacer(Modifier.height(24.dp))
            BigButton(
                stringResource(R.string.start),
                {
                    onStart(
                        GameRoute(
                            mode = mode.name, topics = topic.name, difficulty = difficulty.name,
                            count = if (mode == GameMode.QUIZ) count else 0,
                            focusTable = table, ordered = ordered,
                        ),
                    )
                },
                Modifier.fillMaxWidth(),
                color = topicColor(topic),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun DifficultyOption(d: Difficulty, selected: Boolean, color: Color, onClick: () -> Unit) {
    val bg = if (selected) color else MaterialTheme.colorScheme.surface
    val fg = if (selected) contentColorFor(color) else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(bg)
            .border(2.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(listOf("🌱", "🌿", "🌳", "🏔️")[d.ordinal], fontSize = 26.sp)
        Spacer(Modifier.size(12.dp))
        Column {
            Text(difficultyName(d), style = MaterialTheme.typography.titleMedium, color = fg)
            Text(difficultyDescription(d), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.85f))
        }
    }
}

@HiltViewModel
class LevelMapViewModel @Inject constructor(
    savedState: SavedStateHandle,
    settings: SettingsRepository,
    levels: LevelRepository,
) : ViewModel() {
    private val track = topicTrack(savedState.toRoute<LevelMapRoute>().topic)

    @OptIn(ExperimentalCoroutinesApi::class)
    val progress: StateFlow<List<LevelProgress>> = settings.settings.map { it.activeProfileId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else levels.progress(id, track) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** The Play map: 24 levels in four tiers, each unlocked by passing the one before. */
@Composable
fun LevelMapScreen(topic: Topic, onLevel: (GameRoute) -> Unit, onBack: () -> Unit, vm: LevelMapViewModel = hiltViewModel()) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val byLevel = progress.associateBy { it.level }
    val highest = progress.filter { it.completed }.maxOfOrNull { it.level } ?: 0
    val color = topicColor(topic)
    ScreenScaffold(stringResource(R.string.play_map_title, topicName(topic)), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Difficulty.entries.forEach { tier ->
                val first = tier.ordinal * PlayLevels.PER_TIER + 1
                val last = first + PlayLevels.PER_TIER - 1
                SectionTitle(stringResource(R.string.tier_name, difficultyName(tier), first, last))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    (first..last).forEach { level ->
                        val unlocked = level <= highest + 1
                        val stars = byLevel[level]?.stars ?: 0
                        LevelBubble(level, unlocked, stars, color) {
                            onLevel(
                                GameRoute(
                                    mode = GameMode.PLAY.name, topics = topic.name, difficulty = Difficulty.forLevel(level).name,
                                    count = PlayLevels.questionCount(level), level = level,
                                ),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun LevelBubble(level: Int, unlocked: Boolean, stars: Int, color: Color, onClick: () -> Unit) {
    val label = if (unlocked) stringResource(R.string.level_number, level) + ", " + stringResource(R.string.stars_label, stars) else stringResource(R.string.locked)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(if (unlocked) color else MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = unlocked, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (unlocked) "$level" else "🔒",
                style = MaterialTheme.typography.headlineSmall,
                color = if (unlocked) contentColorFor(color) else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        StarRow(stars, size = 16.dp)
    }
}
