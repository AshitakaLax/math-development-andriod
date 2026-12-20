package com.ashitakalax.mathsprint.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.practice.FactStat
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.domain.repository.AchievementRepository
import com.ashitakalax.mathsprint.domain.repository.BadgeUnlock
import com.ashitakalax.mathsprint.domain.repository.LevelRepository
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SessionRecord
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.EmptyState
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.test.formatDate
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.topics.topicName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class TopicAccuracy(val topic: Topic, val correct: Int, val attempts: Int) {
    val percent: Int get() = if (attempts == 0) 0 else correct * 100 / attempts
}

data class DayActivity(val date: LocalDate, val correct: Int)

data class ProgressUiState(
    val loaded: Boolean = false,
    val profile: Profile? = null,
    val solved: Int = 0,
    val games: Int = 0,
    val stars: Int = 0,
    val accuracy: List<TopicAccuracy> = emptyList(),
    val days: List<DayActivity> = emptyList(),
    /** Mastery 0 to 5 of each times-table fact, keyed `MUL_a_b` with a ≤ b. */
    val mastery: Map<String, Int> = emptyMap(),
    val recent: List<SessionRecord> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(
    settings: SettingsRepository,
    profiles: ProfileRepository,
    progress: ProgressRepository,
    levels: LevelRepository,
    private val clock: Clock,
) : ViewModel() {
    val state: StateFlow<ProgressUiState> = settings.settings.map { it.activeProfileId }.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf(ProgressUiState(loaded = true))
        combine(profiles.profile(id), progress.sessions(id), progress.factStatsFlow(id, ""), levels.allProgress(id)) { profile, sessions, facts, lv ->
            build(profile, sessions, facts, lv.filter { it.completed }.sumOf { it.stars })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    private fun build(profile: Profile?, sessions: List<SessionRecord>, facts: List<FactStat>, stars: Int): ProgressUiState {
        val zone = ZoneId.systemDefault()
        val today = clock.today()
        val byDay = sessions.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
        val days = (13 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            DayActivity(date, byDay[date].orEmpty().sumOf { it.correctCount })
        }
        val accuracy = Topic.entries.mapNotNull { topic ->
            val mine = facts.filter { it.factKey.startsWith(topic.factPrefix) }
            if (mine.isEmpty()) null else TopicAccuracy(topic, mine.sumOf { it.correct }, mine.sumOf { it.attempts })
        }
        val mastery = facts.filter { it.factKey.startsWith("MUL_") }.associate { it.factKey to it.masteryLevel }
        return ProgressUiState(
            loaded = true,
            profile = profile,
            solved = sessions.sumOf { it.correctCount },
            games = sessions.size,
            stars = stars,
            accuracy = accuracy,
            days = days,
            mastery = mastery,
            recent = sessions.sortedByDescending { it.timestamp }.take(10),
        )
    }
}

/** The name of a game mode as the app shows it. */
@Composable
fun modeName(mode: GameMode): String = stringResource(
    when (mode) {
        GameMode.LEARN -> R.string.mode_learn
        GameMode.PLAY -> R.string.mode_play
        GameMode.PRACTICE -> R.string.mode_practice
        GameMode.QUIZ -> R.string.mode_quiz
        GameMode.TEST -> R.string.mode_test
        GameMode.DUEL -> R.string.mode_duel
        GameMode.DAILY -> R.string.daily_challenge
        GameMode.PUZZLE -> R.string.mode_puzzles
        GameMode.ONLINE -> R.string.mode_online
    },
)

@Composable
fun ProgressScreen(onBack: () -> Unit, vm: ProgressViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenScaffold(stringResource(R.string.progress_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (s.loaded && s.games == 0) {
                EmptyState("📈", stringResource(R.string.progress_empty))
                return@ContentColumn
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("✅", "${s.solved}", stringResource(R.string.progress_solved), Modifier.weight(1f))
                StatTile("🔥", "${s.profile?.streak?.longest ?: 0}", stringResource(R.string.progress_streak), Modifier.weight(1f))
                StatTile("⭐", "${s.stars}", stringResource(R.string.progress_stars), Modifier.weight(1f))
            }

            SectionTitle(stringResource(R.string.progress_activity))
            Panel(Modifier.fillMaxWidth()) { ActivityChart(s.days) }

            if (s.accuracy.isNotEmpty()) {
                SectionTitle(stringResource(R.string.progress_accuracy))
                Panel(Modifier.fillMaxWidth()) {
                    s.accuracy.forEach { AccuracyRow(it) }
                }
            }

            SectionTitle(stringResource(R.string.progress_heatmap))
            Panel(Modifier.fillMaxWidth()) { MasteryHeatmap(s.mastery) }

            if (s.recent.isNotEmpty()) {
                SectionTitle(stringResource(R.string.progress_recent))
                s.recent.forEach { RecentRow(it) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** One headline number with its label: a stat tile rather than a chart. */
@Composable
private fun StatTile(emoji: String, value: String, label: String, modifier: Modifier) {
    Panel(modifier.semantics(mergeDescendants = true) {}, padding = 12.dp) {
        Text(emoji, fontSize = 22.sp)
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.Black)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Right answers per day for two weeks: one series, so one hue and no legend. Bars are
 * anchored to the baseline with rounded tops and a small gap; tapping a bar reads out its day.
 */
@Composable
private fun ActivityChart(days: List<DayActivity>) {
    var picked by rememberSaveable { mutableIntStateOf(days.lastIndex) }
    val max = (days.maxOfOrNull { it.correct } ?: 0).coerceAtLeast(1)
    val bar = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val day = days.getOrNull(picked)
    if (day != null) {
        Text(
            pluralStringResource(R.plurals.progress_day, day.correct, dayLabel(day.date), day.correct),
            style = MaterialTheme.typography.titleMedium,
        )
    }
    Text(stringResource(R.string.progress_tap_bar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { i, d ->
            val description = pluralStringResource(R.plurals.progress_day, d.correct, dayLabel(d.date), d.correct)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(role = Role.Button) { picked = i }
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.BottomCenter,
            ) {
                val fraction = d.correct.toFloat() / max
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(if (d.correct == 0) 0.02f else fraction.coerceAtLeast(0.04f))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (d.correct == 0) track else if (i == picked) bar else bar.copy(alpha = 0.6f).compositeOver(MaterialTheme.colorScheme.surface)),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        days.forEachIndexed { i, d ->
            Text(
                if (i % 2 == 1 || i == days.lastIndex) d.date.dayOfMonth.toString() else "",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun dayLabel(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US) + " " + date.month.getDisplayName(TextStyle.SHORT, Locale.US) + " " + date.dayOfMonth

@Composable
private fun AccuracyRow(a: TopicAccuracy) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a.topic.emoji + " " + topicName(a.topic), Modifier.width(150.dp), style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(a.percent / 100f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary))
        }
        Text(stringResource(R.string.percent, a.percent), Modifier.width(56.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * The 12 × 12 times table, each square shaded by how well the fact is known: one hue from light
 * to dark, with untried facts in neutral grey. Tapping a square names the fact and its level.
 */
@Composable
private fun MasteryHeatmap(mastery: Map<String, Int>) {
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    val hue = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val untried = MaterialTheme.colorScheme.surfaceVariant
    fun level(a: Int, b: Int) = mastery["MUL_${minOf(a, b)}_${maxOf(a, b)}"] ?: 0
    fun shade(level: Int): Color = if (level == 0) untried else hue.copy(alpha = 0.18f + 0.164f * level).compositeOver(surface)
    Text(stringResource(R.string.progress_heatmap_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    if (picked >= 0) {
        val a = picked / 12 + 1
        val b = picked % 12 + 1
        val lv = level(a, b)
        Text(
            if (lv == 0) "$a × $b = ${a * b} · " + stringResource(R.string.progress_untried) else stringResource(R.string.progress_mastery_cell, a, b, lv),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(6.dp))
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = (maxWidth - 24.dp) / 12
        Column {
            Row {
                Spacer(Modifier.size(24.dp))
                (1..12).forEach { b ->
                    Text("$b", Modifier.width(cell), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            (1..12).forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$a", Modifier.width(24.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    (1..12).forEach { b ->
                        val lv = level(a, b)
                        val index = (a - 1) * 12 + (b - 1)
                        val description = stringResource(R.string.progress_mastery_cell, a, b, lv)
                        Box(
                            Modifier
                                .width(cell)
                                .aspectRatio(1f)
                                .padding(1.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(shade(lv))
                                .then(if (index == picked) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp)) else Modifier)
                                .clickable(role = Role.Button) { picked = index }
                                .semantics { contentDescription = description },
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.progress_mastery_legend_new), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        (0..5).forEach { lv -> Box(Modifier.size(18.dp).padding(1.dp).clip(RoundedCornerShape(3.dp)).background(shade(lv))) }
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.progress_mastery_legend_mastered), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecentRow(record: SessionRecord) {
    val topic = Topic.entries.firstOrNull { it.name == record.topic }
    val puzzle = PuzzleType.entries.firstOrNull { it.name == record.topic }
    val what = when {
        topic != null -> topicName(topic)
        puzzle != null -> UiText(puzzle.title).asString()
        else -> ""
    }
    Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(topic?.emoji ?: puzzle?.emoji ?: "🎮", fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(listOf(modeName(record.mode), what).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                Text(formatDate(record.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.results_score, record.correctCount, record.totalQuestions), style = MaterialTheme.typography.titleSmall)
            if (record.won == true) Text("  🏆")
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Badges

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BadgesViewModel @Inject constructor(
    settings: SettingsRepository,
    achievements: AchievementRepository,
) : ViewModel() {
    val unlocked: StateFlow<Map<Badge, BadgeUnlock>> = settings.settings.map { it.activeProfileId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else achievements.unlocked(id) }
        .map { list -> list.associateBy { it.badge } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@Composable
fun BadgesScreen(onBack: () -> Unit, vm: BadgesViewModel = hiltViewModel()) {
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    ScreenScaffold(stringResource(R.string.badges_title), onBack) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.badges_count, unlocked.size, Badge.entries.size), style = MaterialTheme.typography.titleMedium)
            }
            items(Badge.entries) { badge -> BadgeCard(badge, unlocked[badge]) }
        }
    }
}

@Composable
private fun BadgeCard(badge: Badge, unlock: BadgeUnlock?) {
    val earned = unlock != null
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (earned) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .semantics(mergeDescendants = true) {}
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (earned) badge.emoji else "🔒", fontSize = 40.sp, modifier = Modifier.padding(bottom = 6.dp))
        Text(UiText(badge.title).asString(), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(UiText(badge.description).asString(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            if (unlock != null) stringResource(R.string.badge_earned_on, formatDate(unlock.unlockedAt)) else stringResource(R.string.badge_locked),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
