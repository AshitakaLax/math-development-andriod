package com.ashitakalax.mathsprint.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.di.ApplicationScope
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton

enum class Sound(val resId: Int) {
    CORRECT(R.raw.sfx_correct),
    WRONG(R.raw.sfx_wrong),
    DIAMOND(R.raw.sfx_diamond),
    LEVEL_UP(R.raw.sfx_level_up),
    POP(R.raw.sfx_pop),
    TICK(R.raw.sfx_tick),
    GO(R.raw.sfx_go),
}

/** Plays the short sound effects, unless sound is turned off in Settings. */
@Singleton
class SoundPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    @Volatile
    private var enabled = true
    private var pool: SoundPool? = null
    private val ids = mutableMapOf<Sound, Int>()

    init {
        settings.settings.onEach { enabled = it.soundEnabled }.launchIn(scope)
    }

    @Synchronized
    private fun pool(): SoundPool = pool ?: SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
        .also { created ->
            pool = created
            Sound.entries.forEach { ids[it] = created.load(context, it.resId, 1) }
        }

    /** Loads the sounds ahead of the first game, so the first chime is not late. */
    fun warmUp() {
        pool()
    }

    fun play(sound: Sound) {
        if (!enabled) return
        val p = pool()
        ids[sound]?.let { p.play(it, 0.8f, 0.8f, 1, 0, 1f) }
    }
}
