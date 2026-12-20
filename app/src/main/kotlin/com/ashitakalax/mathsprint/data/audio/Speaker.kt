package com.ashitakalax.mathsprint.data.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import com.ashitakalax.mathsprint.di.ApplicationScope
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads facts and lessons aloud with the device's own text-to-speech engine, in US English.
 * It works offline when the engine has the voice installed, and stays quiet when there is none.
 */
@Singleton
class Speaker @Inject constructor(
    @ApplicationContext private val context: Context,
    settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    @Volatile
    private var enabled = true
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    init {
        settings.settings.onEach {
            enabled = it.ttsEnabled
            if (!enabled) stop()
        }.launchIn(scope)
    }

    @Synchronized
    fun speak(text: String) {
        if (!enabled || text.isBlank()) return
        val engine = tts
        if (engine == null) {
            pending = text
            tts = TextToSpeech(context) { status -> onReady(status) }
            return
        }
        if (!ready) {
            pending = text
            return
        }
        engine.speak(forSpeech(text), TextToSpeech.QUEUE_FLUSH, null, "mathsprint")
    }

    @Synchronized
    fun stop() {
        pending = null
        tts?.stop()
    }

    @Synchronized
    private fun onReady(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        val result = engine.setLanguage(Locale.US)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) return
        engine.setSpeechRate(0.9f)
        ready = true
        pending?.let { engine.speak(forSpeech(it), TextToSpeech.QUEUE_FLUSH, null, "mathsprint") }
        pending = null
    }

    companion object {
        /** Spells out the symbols a speech engine would skip or misread. */
        fun forSpeech(text: String): String = text
            .replace("×", " times ")
            .replace("÷", " divided by ")
            .replace("−", " minus ")
            .replace("+", " plus ")
            .replace("=", " equals ")
            .replace("√", " the square root of ")
            .replace("²", " squared ")
            .replace("³", " cubed ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
