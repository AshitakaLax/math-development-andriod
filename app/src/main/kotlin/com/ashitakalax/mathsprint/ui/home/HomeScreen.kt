package com.ashitakalax.mathsprint.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.gamification.DiamondRules
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.ui.components.AvatarCircle
import com.ashitakalax.mathsprint.ui.components.DiamondChip
import com.ashitakalax.mathsprint.ui.components.ModeCard
import com.ashitakalax.mathsprint.ui.components.StreakChip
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
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    settings: SettingsRepository,
    progress: ProgressRepository,
    private val clock: Clock,
) : ViewModel() {
    /** True while today's daily challenge has not been played; null until the history has loaded. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val dailyAvailable: StateFlow<Boolean?> = settings.settings
        .map { it.activeProfileId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else progress.sessions(id, GameMode.DAILY) }
        .map { sessions ->
            val today = clock.today()
            sessions.none { Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate() == today }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun today() = clock.today()
}

enum class HomeAction { LEARN, PLAY, PRACTICE, QUIZ, TEST, DUEL, PUZZLES, TABLES, SOLVER, ONLINE, DAILY, PROGRESS, BADGES, SHOP, SETTINGS, SWITCH_PLAYER }

private data class ModeItem(val action: HomeAction, val emoji: String, val title: Int, val description: Int, val color: Color)

private val modes = listOf(
    ModeItem(HomeAction.PLAY, "🎮", R.string.mode_play, R.string.mode_play_desc, Color(0xFFF27B13)),
    ModeItem(HomeAction.LEARN, "📖", R.string.mode_learn, R.string.mode_learn_desc, Color(0xFF22A45D)),
    ModeItem(HomeAction.PRACTICE, "🎯", R.string.mode_practice, R.string.mode_practice_desc, Color(0xFF3B82F6)),
    ModeItem(HomeAction.QUIZ, "❓", R.string.mode_quiz, R.string.mode_quiz_desc, Color(0xFF8B5CF6)),
    ModeItem(HomeAction.TEST, "📝", R.string.mode_test, R.string.mode_test_desc, Color(0xFF0E7490)),
    ModeItem(HomeAction.DUEL, "⚔️", R.string.mode_duel, R.string.mode_duel_desc, Color(0xFFE5484D)),
    ModeItem(HomeAction.PUZZLES, "🧩", R.string.mode_puzzles, R.string.mode_puzzles_desc, Color(0xFFDB2777)),
    ModeItem(HomeAction.TABLES, "🔢", R.string.mode_tables, R.string.mode_tables_desc, Color(0xFF0EA5A4)),
    ModeItem(HomeAction.SOLVER, "💡", R.string.mode_solver, R.string.mode_solver_desc, Color(0xFF475569)),
    ModeItem(HomeAction.ONLINE, "🤖", R.string.mode_online, R.string.mode_online_desc, Color(0xFF6D5BD0)),
)

@Composable
fun HomeScreen(profile: Profile, onAction: (HomeAction) -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val dailyAvailable by vm.dailyAvailable.collectAsStateWithLifecycle()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Header(profile, profile.streak.shownOn(vm.today()), onAction)
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            DailyCard(dailyAvailable) { onAction(HomeAction.DAILY) }
        }
        items(modes, key = { it.action }) { m ->
            ModeCard(m.emoji, stringResource(m.title), stringResource(m.description), m.color, { onAction(m.action) })
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NavTile("📈", stringResource(R.string.nav_progress), Modifier.weight(1f)) { onAction(HomeAction.PROGRESS) }
                NavTile("🏅", stringResource(R.string.nav_badges), Modifier.weight(1f)) { onAction(HomeAction.BADGES) }
                NavTile("🛍️", stringResource(R.string.nav_shop), Modifier.weight(1f)) { onAction(HomeAction.SHOP) }
                NavTile("⚙️", stringResource(R.string.nav_settings), Modifier.weight(1f)) { onAction(HomeAction.SETTINGS) }
            }
        }
    }
}

@Composable
private fun Header(profile: Profile, streak: Int, onAction: (HomeAction) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.switch_player)) { onAction(HomeAction.SWITCH_PLAYER) },
        ) { AvatarCircle(profile.avatar, 60.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.hello_name, profile.name), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StreakChip(streak)
        Spacer(Modifier.width(8.dp))
        DiamondChip(profile.diamonds)
    }
}

@Composable
private fun DailyCard(available: Boolean?, onClick: () -> Unit) {
    // Until the history has loaded the card looks ready but does nothing, so it never flashes "done".
    val done = available == false
    val colors = if (done) listOf(Color(0xFF9AA3AF), Color(0xFF6B7280)) else listOf(Color(0xFFFFB400), Color(0xFFF27B13))
    Card(
        onClick = onClick,
        enabled = available == true,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(colors))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (done) "✅" else "📅", fontSize = 40.sp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.daily_challenge), style = MaterialTheme.typography.titleLarge, color = Color.White)
                if (available != null) {
                    Text(
                        if (available) stringResource(R.string.daily_challenge_ready, DiamondRules.DAILY_CHALLENGE) else stringResource(R.string.daily_challenge_done),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun NavTile(emoji: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(emoji, fontSize = 26.sp)
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
    }
}
