package com.ashitakalax.mathsprint.ui.shop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.data.audio.Sound
import com.ashitakalax.mathsprint.data.repository.CosmeticIds
import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.domain.gamification.Avatar
import com.ashitakalax.mathsprint.domain.gamification.DiamondRules
import com.ashitakalax.mathsprint.domain.repository.CosmeticRepository
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.AvatarCircle
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.DiamondChip
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.themeSwatch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShopUiState(val profile: Profile? = null, val owned: Set<String> = emptySet())

enum class ShopEvent { BOUGHT, NOT_ENOUGH }

/**
 * Spends diamonds on things that are only for fun: colour themes, animals and extra hints.
 * Diamonds come only from playing; there is nothing to buy with money.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShopViewModel @Inject constructor(
    settings: SettingsRepository,
    private val profiles: ProfileRepository,
    private val cosmetics: CosmeticRepository,
) : ViewModel() {
    val state: StateFlow<ShopUiState> = settings.settings.map { it.activeProfileId }.flatMapLatest { id ->
        if (id == null) flowOf(ShopUiState()) else combine(profiles.profile(id), cosmetics.owned(id)) { p, owned -> ShopUiState(p, owned) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShopUiState())

    private val _events = MutableSharedFlow<ShopEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ShopEvent> = _events.asSharedFlow()

    fun theme(theme: AppTheme) {
        val p = state.value.profile ?: return
        viewModelScope.launch {
            val owned = CosmeticIds.ownsTheme(state.value.owned, theme)
            if (owned || cosmetics.buy(p.id, CosmeticIds.theme(theme), theme.price)) {
                profiles.setTheme(p.id, theme)
                if (!owned) _events.emit(ShopEvent.BOUGHT)
            } else {
                _events.emit(ShopEvent.NOT_ENOUGH)
            }
        }
    }

    fun avatar(avatar: Avatar) {
        val p = state.value.profile ?: return
        viewModelScope.launch {
            val owned = CosmeticIds.ownsAvatar(state.value.owned, avatar)
            if (owned || cosmetics.buy(p.id, CosmeticIds.avatar(avatar), avatar.price)) {
                profiles.update(p.id, p.name, avatar, p.gradeLevel)
                if (!owned) _events.emit(ShopEvent.BOUGHT)
            } else {
                _events.emit(ShopEvent.NOT_ENOUGH)
            }
        }
    }

    fun hints(count: Int) {
        val p = state.value.profile ?: return
        viewModelScope.launch {
            _events.emit(if (profiles.buyHints(p.id, count, count * DiamondRules.EXTRA_HINT_PRICE)) ShopEvent.BOUGHT else ShopEvent.NOT_ENOUGH)
        }
    }

    companion object {
        val HINT_PACKS = listOf(3, 10)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShopScreen(onBack: () -> Unit, vm: ShopViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val feedback = LocalFeedback.current
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                ShopEvent.BOUGHT -> feedback.play(Sound.DIAMOND)
                ShopEvent.NOT_ENOUGH -> {
                    feedback.wrong()
                    snackbar.showSnackbar(resources.getString(R.string.shop_not_enough))
                }
            }
        }
    }
    val profile = s.profile
    ScreenScaffold(stringResource(R.string.shop_title), onBack, actions = { if (profile != null) DiamondChip(profile.diamonds, Modifier.padding(end = 8.dp)) }) { padding ->
        // Nothing until the player has loaded, so the theme in use never shows a "Use" button.
        if (profile == null) return@ScreenScaffold
        Box {
            ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(8.dp))
                Panel(Modifier.fillMaxWidth(), padding = 12.dp) { Text("💎 " + stringResource(R.string.shop_note), style = MaterialTheme.typography.bodyMedium) }

                SectionTitle(stringResource(R.string.shop_themes))
                AppTheme.entries.forEach { theme ->
                    val owned = CosmeticIds.ownsTheme(s.owned, theme)
                    val inUse = profile?.activeTheme == theme
                    ThemeRow(theme, owned, inUse) { vm.theme(theme) }
                    Spacer(Modifier.height(8.dp))
                }

                SectionTitle(stringResource(R.string.shop_avatars))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar.entries.forEach { avatar ->
                        val owned = CosmeticIds.ownsAvatar(s.owned, avatar)
                        AvatarItem(avatar, owned, profile?.avatar == avatar) { vm.avatar(avatar) }
                    }
                }

                SectionTitle(stringResource(R.string.shop_hints))
                if (profile != null) Text(stringResource(R.string.extra_hints_left, profile.extraHints), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShopViewModel.HINT_PACKS.forEach { count ->
                        Panel(Modifier.weight(1f), padding = 12.dp) {
                            Text("💡 " + stringResource(R.string.shop_hint_pack, count), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            BigButton(stringResource(R.string.shop_buy, count * DiamondRules.EXTRA_HINT_PRICE), { vm.hints(count) }, Modifier.fillMaxWidth())
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

@Composable
private fun ThemeRow(theme: AppTheme, owned: Boolean, inUse: Boolean, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(theme.emoji, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(UiText(theme.title).asString(), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    themeSwatch(theme).forEach { color ->
                        Box(Modifier.size(22.dp).clip(CircleShape).background(color).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                    }
                }
            }
            when {
                inUse -> Text(stringResource(R.string.shop_in_use), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                owned -> SecondaryButton(stringResource(R.string.shop_use), onClick)
                else -> BigButton(stringResource(R.string.shop_buy, theme.price), onClick)
            }
        }
    }
}

@Composable
private fun AvatarItem(avatar: Avatar, owned: Boolean, inUse: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
        AvatarCircle(avatar, 64.dp, selected = inUse)
        Spacer(Modifier.height(4.dp))
        when {
            inUse -> Text(stringResource(R.string.shop_in_use), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            owned -> SecondaryButton(stringResource(R.string.shop_use), onClick, Modifier.fillMaxWidth())
            else -> SecondaryButton(stringResource(R.string.shop_buy, avatar.price), onClick, Modifier.fillMaxWidth())
        }
    }
}
