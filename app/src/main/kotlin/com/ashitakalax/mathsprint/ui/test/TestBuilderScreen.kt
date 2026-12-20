package com.ashitakalax.mathsprint.ui.test

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SessionRecord
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ChoiceRow
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.components.ToggleChip
import com.ashitakalax.mathsprint.ui.navigation.GameRoute
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import com.ashitakalax.mathsprint.ui.theme.topicColor
import com.ashitakalax.mathsprint.ui.topics.difficultyName
import com.ashitakalax.mathsprint.ui.topics.topicName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TestBuilderViewModel @Inject constructor(
    settings: SettingsRepository,
    progress: ProgressRepository,
) : ViewModel() {
    val history: StateFlow<List<SessionRecord>> = settings.settings.map { it.activeProfileId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else progress.sessions(id, GameMode.TEST) }
        .map { it.sortedByDescending(SessionRecord::timestamp).take(20) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** Builds a test: topics, difficulty, length and an optional time limit. Tests have no hints. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestBuilderScreen(onStart: (GameRoute) -> Unit, onBack: () -> Unit, vm: TestBuilderViewModel = hiltViewModel()) {
    val history by vm.history.collectAsStateWithLifecycle()
    var chosen by rememberSaveable { mutableStateOf(setOf(Topic.ADDITION.name, Topic.SUBTRACTION.name)) }
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.ELEMENTARY) }
    var count by rememberSaveable { mutableIntStateOf(20) }
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    ScreenScaffold(stringResource(R.string.test_builder_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionTitle(stringResource(R.string.pick_topics))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Topic.entries.forEach { t ->
                    ToggleChip(
                        t.emoji + "  " + topicName(t),
                        t.name in chosen,
                        { on -> chosen = if (on) chosen + t.name else chosen - t.name },
                        color = topicColor(t),
                    )
                }
            }
            SectionTitle(stringResource(R.string.difficulty))
            ChoiceRow(Difficulty.entries, difficulty, { difficultyName(it) }, { difficulty = it })
            SectionTitle(stringResource(R.string.question_count))
            ChoiceRow(listOf(10, 20, 30, 50), count, { "$it" }, { count = it })
            SectionTitle(stringResource(R.string.test_time_limit))
            ChoiceRow(
                listOf(0, 5, 10, 15, 20),
                minutes,
                { if (it == 0) stringResource(R.string.test_no_limit) else stringResource(R.string.test_minutes, it) },
                { minutes = it },
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.test_rules), style = MaterialTheme.typography.bodyLarge)
            if (chosen.isEmpty()) {
                Text(stringResource(R.string.choose_at_least_one_topic), color = LocalGameColors.current.wrong, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(16.dp))
            BigButton(
                stringResource(R.string.test_start),
                {
                    val topics = Topic.entries.filter { it.name in chosen }.joinToString(",") { it.name }
                    onStart(GameRoute(GameMode.TEST.name, topics, difficulty.name, count = count, timeLimitSeconds = minutes * 60))
                },
                Modifier.fillMaxWidth(),
                enabled = chosen.isNotEmpty(),
                leading = "📝",
            )
            if (history.isNotEmpty()) {
                SectionTitle(stringResource(R.string.test_history))
                history.forEach { record ->
                    TestHistoryRow(record)
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.US)

/** A date the way the app shows it, such as "Dec 20, 2026". */
fun formatDate(epochMs: Long): String = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat)

@Composable
private fun TestHistoryRow(record: SessionRecord) {
    val percent = if (record.totalQuestions == 0) 0 else record.correctCount * 100 / record.totalQuestions
    val topic = Topic.entries.firstOrNull { it.name == record.topic }
    Panel(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (topic?.emoji ?: "🧮") + "  " + formatDate(record.timestamp),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(difficultyName(record.difficulty), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.results_score, record.correctCount, record.totalQuestions) + "  ·  " + stringResource(R.string.percent, percent),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
