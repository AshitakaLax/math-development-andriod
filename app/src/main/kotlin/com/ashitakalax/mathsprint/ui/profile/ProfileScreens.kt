package com.ashitakalax.mathsprint.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import com.ashitakalax.mathsprint.data.repository.CosmeticIds
import com.ashitakalax.mathsprint.domain.gamification.Avatar
import com.ashitakalax.mathsprint.domain.repository.CosmeticRepository
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.ui.components.AvatarCircle
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ChoiceChip
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.DiamondChip
import com.ashitakalax.mathsprint.ui.components.MinTouch
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.navigation.ProfileEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Who's playing? One card per player, and one to add a player. */
@Composable
fun ProfilesScreen(
    profiles: List<Profile>,
    onSelect: (Profile) -> Unit,
    onEdit: (Profile) -> Unit,
    onAdd: () -> Unit,
    onBack: (() -> Unit)?,
) {
    ScreenScaffold(stringResource(R.string.who_is_playing), onBack) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(profiles, key = { it.id }) { p ->
                Card(
                    onClick = { onSelect(p) },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { onEdit(p) }, modifier = Modifier.size(MinTouch)) {
                                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit))
                            }
                        }
                        AvatarCircle(p.avatar, 84.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(p.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        DiamondChip(p.diamonds)
                    }
                }
            }
            item {
                Card(
                    onClick = onAdd,
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp).height(196.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("➕", fontSize = 44.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.add_player), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

data class ProfileEditState(
    val isNew: Boolean = true,
    val firstRun: Boolean = false,
    val name: String = "",
    val avatar: Avatar = Avatar.CAT,
    val grade: Int = 2,
    val avatars: List<Avatar> = Avatar.entries.filter { it.price == 0 },
    val canDelete: Boolean = false,
)

@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val cosmetics: CosmeticRepository,
) : ViewModel() {
    private val id = savedState.toRoute<ProfileEditRoute>().profileId
    private val _state = MutableStateFlow(ProfileEditState(isNew = id < 0))
    val state: StateFlow<ProfileEditState> = _state
    private val _done = MutableSharedFlow<Unit>()
    val done: SharedFlow<Unit> = _done

    init {
        viewModelScope.launch {
            val all = profiles.profiles().first()
            if (id >= 0) {
                val p = profiles.get(id) ?: return@launch
                val owned = cosmetics.owned(id).first()
                _state.value = ProfileEditState(
                    isNew = false, name = p.name, avatar = p.avatar, grade = p.gradeLevel,
                    avatars = Avatar.entries.filter { CosmeticIds.ownsAvatar(owned, it) || it == p.avatar },
                    canDelete = true,
                )
            } else {
                _state.update { it.copy(firstRun = all.isEmpty(), avatar = Avatar.entries[all.size % 10]) }
            }
        }
    }

    fun setName(name: String) = _state.update { it.copy(name = name.take(MAX_NAME)) }
    fun setAvatar(avatar: Avatar) = _state.update { it.copy(avatar = avatar) }
    fun setGrade(grade: Int) = _state.update { it.copy(grade = grade) }

    fun save() {
        val s = _state.value
        if (s.name.isBlank()) return
        viewModelScope.launch {
            if (s.isNew) {
                val newId = profiles.create(s.name, s.avatar, s.grade)
                settings.update { it.copy(activeProfileId = newId) }
            } else {
                profiles.update(id, s.name, s.avatar, s.grade)
            }
            _done.emit(Unit)
        }
    }

    fun delete() {
        viewModelScope.launch {
            profiles.delete(id)
            val remaining = profiles.profiles().first()
            settings.update { s -> if (s.activeProfileId == id) s.copy(activeProfileId = remaining.firstOrNull()?.id) else s }
            _done.emit(Unit)
        }
    }

    companion object {
        const val MAX_NAME = 20
    }
}

@Composable
fun ProfileEditScreen(onDone: () -> Unit, onBack: (() -> Unit)?, vm: ProfileEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.done.collect { onDone() } }
    val title = stringResource(if (s.isNew) R.string.new_player else R.string.edit_player)
    ScreenScaffold(title, onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (s.firstRun) {
                Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarCircle(s.avatar, 72.dp)
                Spacer(Modifier.width(16.dp))
                OutlinedTextField(
                    value = s.name,
                    onValueChange = vm::setName,
                    label = { Text(stringResource(R.string.player_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                stringResource(R.string.player_name_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            SectionTitle(stringResource(R.string.pick_animal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                s.avatars.forEach { a ->
                    AvatarCircle(
                        a, 64.dp,
                        Modifier.selectable(selected = a == s.avatar, role = Role.RadioButton, onClick = { vm.setAvatar(a) }),
                        selected = a == s.avatar,
                    )
                }
            }
            SectionTitle(stringResource(R.string.grade_level))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..7).forEach { g ->
                    val label = when (g) {
                        0 -> stringResource(R.string.grade_k)
                        7 -> stringResource(R.string.grade_adult)
                        else -> "$g"
                    }
                    ChoiceChip(label, g == s.grade, { vm.setGrade(g) }, Modifier.size(width = if (g == 7) 140.dp else MinTouch + 8.dp, height = MinTouch))
                }
            }
            Spacer(Modifier.height(28.dp))
            BigButton(stringResource(R.string.save), vm::save, Modifier.fillMaxWidth(), enabled = s.name.isNotBlank())
            if (s.canDelete) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(MinTouch)) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_player_title, s.name)) },
            text = { Text(stringResource(R.string.delete_player_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
