package com.ashitakalax.mathsprint.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.PlayLevels
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.display
import com.ashitakalax.mathsprint.domain.session.AnsweredQuestion
import com.ashitakalax.mathsprint.domain.session.SessionSummary
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.ui.components.AnswerText
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.MathTokens
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.components.StarRow
import com.ashitakalax.mathsprint.ui.components.popIn
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import com.ashitakalax.mathsprint.ui.theme.topicColor
import com.ashitakalax.mathsprint.ui.topics.topicName

@Composable
fun ResultsView(
    state: GameUiState,
    summary: SessionSummary,
    onPlayAgain: () -> Unit,
    onNextLevel: (() -> Unit)?,
    onExit: () -> Unit,
) {
    val mode = summary.config.mode
    val showAll = mode == GameMode.QUIZ || mode == GameMode.TEST
    val reviewItems = if (showAll) summary.review else summary.review.filterNot { it.isCorrect }
    val game = LocalGameColors.current
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val headline = when {
                summary.percent >= 90 -> R.string.results_great
                summary.percent >= 60 -> R.string.results_good
                else -> R.string.results_keep_going
            }
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (summary.percent >= 90) "🏆" else if (summary.percent >= 60) "🌟" else "💪", fontSize = 64.sp, modifier = Modifier.popIn(summary))
                Text(stringResource(headline), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                if (mode == GameMode.PLAY || mode == GameMode.DAILY) StarRow(summary.stars, Modifier.padding(top = 4.dp), size = 40.dp)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.results_score, summary.correct, summary.total), style = MaterialTheme.typography.titleLarge)
                if (state.timeRanOut) Text(stringResource(R.string.time_up_title), color = game.wrong, style = MaterialTheme.typography.titleMedium)
                if (mode == GameMode.PLAY && !summary.passed) {
                    Text(stringResource(R.string.level_not_passed), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
        }
        item {
            Panel(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                val seconds = (summary.durationMs / 1000).toInt()
                StatLine("⏱️", stringResource(R.string.results_time, stringResource(R.string.time_mm_ss, seconds / 60, seconds % 60)))
                if (mode != GameMode.TEST) StatLine("🔥", stringResource(R.string.results_best_streak, summary.bestStreak))
                val diamonds = state.record?.diamonds ?: summary.diamondsTotal
                StatLine("💎", pluralStringResource(R.plurals.results_diamonds, diamonds, diamonds))
                if (summary.bonusDiamonds > 0) StatLine("🎁", stringResource(R.string.results_bonus, summary.bonusDiamonds))
                state.record?.streak?.let { StatLine("📅", pluralStringResource(R.plurals.day_streak, it.current, it.current)) }
                state.record?.newBadges?.forEach { badge ->
                    StatLine(badge.emoji, stringResource(R.string.results_new_badge, UiText.of(badge.title).asString()))
                }
            }
        }
        if (summary.topicScores.size > 1 || mode == GameMode.TEST) {
            item {
                Panel(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    Text(stringResource(R.string.results_by_topic), style = MaterialTheme.typography.titleMedium)
                    summary.topicScores.forEach { score ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(topicName(score.topic), Modifier.width(130.dp), style = MaterialTheme.typography.bodyLarge)
                            Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(score.percent / 100f).clip(RoundedCornerShape(10.dp)).background(topicColor(score.topic)))
                            }
                            Text(stringResource(R.string.percent, score.percent), Modifier.width(56.dp), textAlign = TextAlign.End)
                        }
                    }
                }
            }
        }
        summary.recommendation?.let { rec ->
            item {
                Panel(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    Text(stringResource(R.string.results_next_step), style = MaterialTheme.typography.titleMedium)
                    Text("👉 " + rec.asString(), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        item {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onNextLevel != null && mode == GameMode.PLAY && summary.passed && (state.level ?: 0) < PlayLevels.COUNT) {
                    BigButton(stringResource(R.string.next_level), onNextLevel, Modifier.fillMaxWidth(), color = game.correct)
                }
                if (mode != GameMode.DAILY) BigButton(stringResource(R.string.play_again), onPlayAgain, Modifier.fillMaxWidth())
                SecondaryButton(stringResource(if (mode == GameMode.PLAY) R.string.back_to_map else R.string.home), onExit, Modifier.fillMaxWidth())
            }
        }
        if (reviewItems.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.results_review), Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
            items(reviewItems) { ReviewRow(it) }
        }
    }
}

@Composable
private fun StatLine(emoji: String, text: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ReviewRow(item: AnsweredQuestion) {
    val game = LocalGameColors.current
    Panel(Modifier.widthIn(max = 640.dp).fillMaxWidth(), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (item.isCorrect) "✅" else "❌", fontSize = 22.sp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(item.question.instruction.asString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (val p = item.question.prompt) {
                    is Prompt.Equation -> MathTokens(p.tokens, fontSize = 22.sp)
                    else -> {}
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                val answer = item.question.answer
                if (answer is Answer.Option) {
                    Text(stringResource(if (answer.index == 0) R.string.left_group else R.string.right_group), color = game.correct)
                } else {
                    AnswerText(answer.display(), 22.sp, game.correct)
                }
                if (!item.isCorrect) {
                    val given = item.given
                    val said = when {
                        given == null -> stringResource(R.string.results_no_answer)
                        given == GameViewModel.FALSE_WHEN_TRUE -> stringResource(R.string.false_label)
                        given is Answer.Option -> stringResource(if (given.index == 0) R.string.left_group else R.string.right_group)
                        else -> given.display()
                    }
                    Text(stringResource(R.string.results_you_said, said), style = MaterialTheme.typography.bodySmall, color = game.wrong)
                }
            }
        }
    }
}
