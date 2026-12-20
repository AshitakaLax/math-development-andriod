package com.ashitakalax.mathsprint.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.repository.FontScale

/** Colours the Material scheme has no slot for. */
@Immutable
data class GameColors(
    val correct: Color,
    val wrong: Color,
    val warning: Color,
    val diamond: Color,
    val star: Color,
    val streak: Color,
    val blank: Color,
    val isDark: Boolean,
)

val LocalGameColors = staticCompositionLocalOf {
    GameColors(Color(0xFF2E9E4F), Color(0xFFD9534F), Color(0xFFF0A202), Color(0xFF2EC4F1), Color(0xFFFFC21A), Color(0xFFFF7A1A), Color(0xFFE3ECFF), false)
}

private data class Palette(val scheme: ColorScheme, val game: GameColors)

private fun light(primary: Long, secondary: Long, tertiary: Long, background: Long, surface: Long, onSurface: Long = 0xFF1E2330): Palette {
    val scheme = lightColorScheme(
        primary = Color(primary),
        onPrimary = Color.White,
        primaryContainer = lerp(Color(primary), Color.White, 0.78f),
        onPrimaryContainer = lerp(Color(primary), Color.Black, 0.55f),
        secondary = Color(secondary),
        onSecondary = Color.White,
        secondaryContainer = lerp(Color(secondary), Color.White, 0.8f),
        onSecondaryContainer = lerp(Color(secondary), Color.Black, 0.55f),
        tertiary = Color(tertiary),
        onTertiary = Color.White,
        background = Color(background),
        onBackground = Color(onSurface),
        surface = Color(surface),
        onSurface = Color(onSurface),
        surfaceVariant = lerp(Color(background), Color(primary), 0.08f),
        onSurfaceVariant = lerp(Color(onSurface), Color.White, 0.25f),
        surfaceContainer = lerp(Color(surface), Color(background), 0.5f),
        surfaceContainerHigh = lerp(Color(surface), Color(primary), 0.06f),
        outline = lerp(Color(onSurface), Color.White, 0.6f),
        outlineVariant = lerp(Color(onSurface), Color.White, 0.82f),
    )
    val game = GameColors(
        correct = Color(0xFF2E9E4F), wrong = Color(0xFFD9534F), warning = Color(0xFFF0A202),
        diamond = Color(0xFF1AA7D8), star = Color(0xFFFFB400), streak = Color(0xFFFF6A00),
        blank = lerp(Color(secondary), Color.White, 0.85f), isDark = false,
    )
    return Palette(scheme, game)
}

private fun dark(primary: Long, secondary: Long, tertiary: Long, background: Long, surface: Long, onSurface: Long, onPrimary: Long = 0xFF10131C): Palette {
    val scheme = darkColorScheme(
        primary = Color(primary),
        onPrimary = Color(onPrimary),
        primaryContainer = lerp(Color(primary), Color(surface), 0.65f),
        onPrimaryContainer = lerp(Color(primary), Color.White, 0.6f),
        secondary = Color(secondary),
        onSecondary = Color(onPrimary),
        secondaryContainer = lerp(Color(secondary), Color(surface), 0.65f),
        onSecondaryContainer = lerp(Color(secondary), Color.White, 0.6f),
        tertiary = Color(tertiary),
        onTertiary = Color(onPrimary),
        background = Color(background),
        onBackground = Color(onSurface),
        surface = Color(surface),
        onSurface = Color(onSurface),
        surfaceVariant = lerp(Color(surface), Color(primary), 0.12f),
        onSurfaceVariant = lerp(Color(onSurface), Color(surface), 0.25f),
        surfaceContainer = lerp(Color(surface), Color(background), 0.3f),
        surfaceContainerHigh = lerp(Color(surface), Color(primary), 0.1f),
        outline = lerp(Color(onSurface), Color(surface), 0.5f),
        outlineVariant = lerp(Color(onSurface), Color(surface), 0.75f),
    )
    val game = GameColors(
        correct = Color(0xFF4CD07D), wrong = Color(0xFFFF7A7A), warning = Color(0xFFFFC145),
        diamond = Color(0xFF5ED8FF), star = Color(0xFFFFD34D), streak = Color(0xFFFF9A3D),
        blank = lerp(Color(secondary), Color(surface), 0.75f), isDark = true,
    )
    return Palette(scheme, game)
}

private fun palette(theme: AppTheme, highContrast: Boolean): Palette {
    if (highContrast) {
        val p = dark(0xFFFFE500, 0xFF00E5FF, 0xFFFFFFFF, 0xFF000000, 0xFF000000, 0xFFFFFFFF, onPrimary = 0xFF000000)
        return p.copy(
            scheme = p.scheme.copy(outline = Color.White, outlineVariant = Color.White, surfaceVariant = Color(0xFF1A1A1A), surfaceContainer = Color(0xFF111111), surfaceContainerHigh = Color(0xFF1A1A1A)),
            game = p.game.copy(correct = Color(0xFF00FF66), wrong = Color(0xFFFF4D4D), blank = Color(0xFF333333)),
        )
    }
    return when (theme) {
        AppTheme.SUNNY -> light(0xFFF27B13, 0xFF2F6FE4, 0xFF8E44D9, 0xFFFFF7E8, 0xFFFFFFFF)
        AppTheme.OCEAN -> light(0xFF0077B6, 0xFF00A6A6, 0xFFFF7F50, 0xFFEAF6FF, 0xFFFFFFFF, 0xFF0B2233)
        AppTheme.FOREST -> light(0xFF2E7D32, 0xFF8D5B3A, 0xFFE0A100, 0xFFEFF6EA, 0xFFFFFFFF, 0xFF1C2A1C)
        AppTheme.SPACE -> dark(0xFF9D8CFF, 0xFFFFD166, 0xFF5EE6C8, 0xFF0B1026, 0xFF19204A, 0xFFEDEBFF)
        AppTheme.CHALKBOARD -> dark(0xFFF7E8B5, 0xFF9CD6FF, 0xFFFFB3C7, 0xFF1F3A30, 0xFF2A4A3E, 0xFFF4F1E6, onPrimary = 0xFF1F3A30)
        AppTheme.NEON -> dark(0xFF39FF88, 0xFFFF3D9A, 0xFF29E7FF, 0xFF0B0B10, 0xFF181820, 0xFFF2F2F7)
    }
}

/** The colour of each topic, the same in every theme so a topic is always recognised. */
fun topicColor(topic: Topic): Color = when (topic) {
    Topic.COUNTING -> Color(0xFFF59E0B)
    Topic.ADDITION -> Color(0xFF22A45D)
    Topic.SUBTRACTION -> Color(0xFFE5484D)
    Topic.MULTIPLICATION -> Color(0xFF3B82F6)
    Topic.DIVISION -> Color(0xFF8B5CF6)
    Topic.EXPONENTS -> Color(0xFF0EA5A4)
    Topic.FRACTIONS -> Color(0xFFDB2777)
}

private val typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.ExtraBold),
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.ExtraBold),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        bodyLarge = t.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp),
    )
}

/** The style of numbers in questions: big and bold, with even figure widths. */
val MathTextStyle = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MathSprintTheme(
    theme: AppTheme = AppTheme.SUNNY,
    highContrast: Boolean = false,
    fontScale: FontScale = FontScale.NORMAL,
    content: @Composable () -> Unit,
) {
    val p = palette(theme, highContrast)
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalGameColors provides p.game,
        LocalDensity provides Density(density.density, density.fontScale * fontScale.factor),
    ) {
        MaterialTheme(colorScheme = p.scheme, typography = typography, shapes = shapes, content = content)
    }
}

/** True for the dark themes, for the status bar icons. */
fun AppTheme.isDark(highContrast: Boolean): Boolean = highContrast || this == AppTheme.SPACE || this == AppTheme.CHALKBOARD || this == AppTheme.NEON

/** Swatches for the shop's theme previews. */
fun themeSwatch(theme: AppTheme): List<Color> {
    val p = palette(theme, false)
    return listOf(p.scheme.background, p.scheme.primary, p.scheme.secondary, p.scheme.tertiary)
}
