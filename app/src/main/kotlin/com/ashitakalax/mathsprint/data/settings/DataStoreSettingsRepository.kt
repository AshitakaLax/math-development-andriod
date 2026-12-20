package com.ashitakalax.mathsprint.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ashitakalax.mathsprint.domain.model.TimerMode
import com.ashitakalax.mathsprint.domain.repository.AppSettings
import com.ashitakalax.mathsprint.domain.repository.FontScale
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The app's preferences, in DataStore. A damaged file reads as the defaults. */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val next = transform(read(prefs))
            prefs[Keys.TIMER_MODE] = next.timerMode.name
            prefs[Keys.SOUND] = next.soundEnabled
            prefs[Keys.HAPTICS] = next.hapticsEnabled
            prefs[Keys.TTS] = next.ttsEnabled
            prefs[Keys.HIGH_CONTRAST] = next.highContrast
            prefs[Keys.FONT_SCALE] = next.fontScale.name
            if (next.activeProfileId != null) prefs[Keys.ACTIVE_PROFILE] = next.activeProfileId!! else prefs.remove(Keys.ACTIVE_PROFILE)
            prefs[Keys.NEGATIVES] = next.allowNegatives
            prefs[Keys.REMAINDERS] = next.divisionRemainders
            prefs[Keys.EQUIVALENT] = next.acceptEquivalentFractions
            prefs[Keys.LARGE_TABLES] = next.largeTables
        }
    }

    private fun read(prefs: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            timerMode = TimerMode.entries.firstOrNull { it.name == prefs[Keys.TIMER_MODE] } ?: defaults.timerMode,
            soundEnabled = prefs[Keys.SOUND] ?: defaults.soundEnabled,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: defaults.hapticsEnabled,
            ttsEnabled = prefs[Keys.TTS] ?: defaults.ttsEnabled,
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: defaults.highContrast,
            fontScale = FontScale.entries.firstOrNull { it.name == prefs[Keys.FONT_SCALE] } ?: defaults.fontScale,
            activeProfileId = prefs[Keys.ACTIVE_PROFILE],
            allowNegatives = prefs[Keys.NEGATIVES] ?: defaults.allowNegatives,
            divisionRemainders = prefs[Keys.REMAINDERS] ?: defaults.divisionRemainders,
            acceptEquivalentFractions = prefs[Keys.EQUIVALENT] ?: defaults.acceptEquivalentFractions,
            largeTables = prefs[Keys.LARGE_TABLES] ?: defaults.largeTables,
        )
    }

    private object Keys {
        val TIMER_MODE = stringPreferencesKey("timerMode")
        val SOUND = booleanPreferencesKey("soundEnabled")
        val HAPTICS = booleanPreferencesKey("hapticsEnabled")
        val TTS = booleanPreferencesKey("ttsEnabled")
        val HIGH_CONTRAST = booleanPreferencesKey("highContrast")
        val FONT_SCALE = stringPreferencesKey("fontScale")
        val ACTIVE_PROFILE = longPreferencesKey("activeProfileId")
        val NEGATIVES = booleanPreferencesKey("allowNegatives")
        val REMAINDERS = booleanPreferencesKey("divisionRemainders")
        val EQUIVALENT = booleanPreferencesKey("acceptEquivalentFractions")
        val LARGE_TABLES = booleanPreferencesKey("largeTables")
    }
}
