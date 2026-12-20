package com.ashitakalax.mathsprint.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.BuildConfig
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.model.TimerMode
import com.ashitakalax.mathsprint.domain.repository.AppSettings
import com.ashitakalax.mathsprint.domain.repository.FontScale
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.ui.components.AvatarCircle
import com.ashitakalax.mathsprint.ui.components.ChoiceRow
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.components.SwitchRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    profiles: ProfileRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings> = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val profiles: StateFlow<List<Profile>> = profiles.profiles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(transform) }
    }
}

@Composable
fun SettingsScreen(onEditPlayer: (Long) -> Unit, onAddPlayer: () -> Unit, onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val players by vm.profiles.collectAsStateWithLifecycle()
    ScreenScaffold(stringResource(R.string.settings_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionTitle(stringResource(R.string.settings_timer))
            ChoiceRow(TimerMode.entries, s.timerMode, { timerName(it) }, { mode -> vm.update { it.copy(timerMode = mode) } })
            Text(
                timerDescription(s.timerMode),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))
            Panel(Modifier.fillMaxWidth(), padding = 8.dp) {
                SwitchRow(stringResource(R.string.settings_sound), s.soundEnabled, { on -> vm.update { it.copy(soundEnabled = on) } })
                SwitchRow(stringResource(R.string.settings_haptics), s.hapticsEnabled, { on -> vm.update { it.copy(hapticsEnabled = on) } })
                SwitchRow(stringResource(R.string.settings_tts), s.ttsEnabled, { on -> vm.update { it.copy(ttsEnabled = on) } })
                SwitchRow(stringResource(R.string.settings_high_contrast), s.highContrast, { on -> vm.update { it.copy(highContrast = on) } })
            }

            SectionTitle(stringResource(R.string.settings_text_size))
            ChoiceRow(
                FontScale.entries,
                s.fontScale,
                {
                    stringResource(
                        when (it) {
                            FontScale.NORMAL -> R.string.text_size_normal
                            FontScale.LARGE -> R.string.text_size_large
                            FontScale.EXTRA_LARGE -> R.string.text_size_extra_large
                        },
                    )
                },
                { scale -> vm.update { it.copy(fontScale = scale) } },
            )

            SectionTitle(stringResource(R.string.settings_math))
            Panel(Modifier.fillMaxWidth(), padding = 8.dp) {
                SwitchRow(stringResource(R.string.settings_negatives), s.allowNegatives, { on -> vm.update { it.copy(allowNegatives = on) } })
                SwitchRow(stringResource(R.string.settings_remainders), s.divisionRemainders, { on -> vm.update { it.copy(divisionRemainders = on) } })
                SwitchRow(stringResource(R.string.settings_equivalent), s.acceptEquivalentFractions, { on -> vm.update { it.copy(acceptEquivalentFractions = on) } })
                SwitchRow(stringResource(R.string.settings_large_tables), s.largeTables, { on -> vm.update { it.copy(largeTables = on) } })
            }

            SectionTitle(stringResource(R.string.settings_players))
            Panel(Modifier.fillMaxWidth(), padding = 8.dp) {
                players.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { onEditPlayer(p.id) }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarCircle(p.avatar, 44.dp, selected = p.id == s.activeProfileId)
                        Spacer(Modifier.width(12.dp))
                        Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("✏️")
                    }
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("+ " + stringResource(R.string.add_player), onAddPlayer, Modifier.fillMaxWidth())
            }

            SectionTitle(stringResource(R.string.settings_about))
            Panel(Modifier.fillMaxWidth()) {
                Column {
                    Text("🛡️ " + stringResource(R.string.settings_about_body), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun timerName(mode: TimerMode): String = stringResource(
    when (mode) {
        TimerMode.RELAXED -> R.string.timer_relaxed
        TimerMode.NORMAL -> R.string.timer_normal
        TimerMode.SPEED -> R.string.timer_speed
    },
)

@Composable
private fun timerDescription(mode: TimerMode): String = stringResource(
    when (mode) {
        TimerMode.RELAXED -> R.string.timer_relaxed_desc
        TimerMode.NORMAL -> R.string.timer_normal_desc
        TimerMode.SPEED -> R.string.timer_speed_desc
    },
)
