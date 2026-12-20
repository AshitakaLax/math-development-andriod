package com.ashitakalax.mathsprint

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ashitakalax.mathsprint.data.audio.SoundPlayer
import com.ashitakalax.mathsprint.data.audio.Speaker
import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.ui.AppViewModel
import com.ashitakalax.mathsprint.ui.LocalAppSettings
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.MathSprintRoot
import com.ashitakalax.mathsprint.ui.rememberDeviceFeedback
import com.ashitakalax.mathsprint.ui.theme.MathSprintTheme
import com.ashitakalax.mathsprint.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var sounds: SoundPlayer

    @Inject lateinit var speaker: Speaker

    private val app: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // The splash stays up until the settings and players are read, so the first screen is the right one.
        splash.setKeepOnScreenCondition { app.state.value.loading }
        enableEdgeToEdge()
        sounds.warmUp()
        setContent {
            val state by app.state.collectAsStateWithLifecycle()
            val theme = state.active?.activeTheme ?: AppTheme.SUNNY
            val dark = theme.isDark(state.settings.highContrast)
            LaunchedEffect(dark) {
                val bars = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            MathSprintTheme(theme, state.settings.highContrast, state.settings.fontScale) {
                val feedback = rememberDeviceFeedback(sounds, speaker, state.settings.hapticsEnabled)
                CompositionLocalProvider(LocalFeedback provides feedback, LocalAppSettings provides state.settings) {
                    if (!state.loading) MathSprintRoot(state, app)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        speaker.stop()
    }
}
