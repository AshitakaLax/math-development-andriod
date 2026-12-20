package com.ashitakalax.mathsprint.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.data.audio.Sound
import com.ashitakalax.mathsprint.data.audio.SoundPlayer
import com.ashitakalax.mathsprint.data.audio.Speaker
import com.ashitakalax.mathsprint.domain.repository.AppSettings
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val profiles: List<Profile> = emptyList(),
    val active: Profile? = null,
)

/** The settings and the player in use, for the theme and for every screen that needs the player. */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    profiles: ProfileRepository,
) : ViewModel() {
    val state: StateFlow<AppUiState> = combine(settingsRepository.settings, profiles.profiles()) { settings, list ->
        AppUiState(loading = false, settings = settings, profiles = list, active = list.firstOrNull { it.id == settings.activeProfileId })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

    fun selectProfile(id: Long) {
        viewModelScope.launch { settingsRepository.update { it.copy(activeProfileId = id) } }
    }
}

/** Sounds, vibration and speech, each one only when Settings allow it. */
interface Feedback {
    fun play(sound: Sound) {}
    fun correct() {}
    fun wrong() {}
    fun tap() {}
    fun speak(text: String) {}
    fun stopSpeaking() {}

    /** Does nothing: for previews and tests. */
    object None : Feedback
}

private class DeviceFeedback(
    private val sounds: SoundPlayer,
    private val speaker: Speaker,
    private val haptics: HapticFeedback,
    private val hapticsOn: Boolean,
) : Feedback {
    override fun play(sound: Sound) = sounds.play(sound)

    override fun correct() {
        sounds.play(Sound.CORRECT)
        if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    override fun wrong() {
        sounds.play(Sound.WRONG)
        if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }

    override fun tap() {
        if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
    }

    override fun speak(text: String) = speaker.speak(text)

    override fun stopSpeaking() = speaker.stop()
}

@Composable
fun rememberDeviceFeedback(sounds: SoundPlayer, speaker: Speaker, hapticsOn: Boolean): Feedback {
    val haptics = LocalHapticFeedback.current
    return remember(sounds, speaker, haptics, hapticsOn) { DeviceFeedback(sounds, speaker, haptics, hapticsOn) }
}

val LocalFeedback = staticCompositionLocalOf<Feedback> { Feedback.None }
val LocalAppSettings = staticCompositionLocalOf { AppSettings() }
