package com.ashitakalax.mathsprint.ui.game

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.data.audio.Sound
import com.ashitakalax.mathsprint.data.audio.Speaker
import com.ashitakalax.mathsprint.domain.generator.Verdict
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.display
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.AnswerBoxes
import com.ashitakalax.mathsprint.ui.components.AnswerText
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.BlankBox
import com.ashitakalax.mathsprint.ui.components.Confetti
import com.ashitakalax.mathsprint.ui.components.DiamondChip
import com.ashitakalax.mathsprint.ui.components.Keypad
import com.ashitakalax.mathsprint.ui.components.MinTouch
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.PromptView
import com.ashitakalax.mathsprint.ui.components.StreakChip
import com.ashitakalax.mathsprint.ui.components.TimerBar
import com.ashitakalax.mathsprint.ui.components.VisualView
import com.ashitakalax.mathsprint.ui.components.contentColorFor
import com.ashitakalax.mathsprint.ui.components.popIn
import com.ashitakalax.mathsprint.ui.components.shake
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.text.resolve
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import kotlin.math.roundToInt

@Composable
fun GameScreen(
    onExit: () -> Unit,
    onNextLevel: (Int) -> Unit,
    vm: GameViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val feedback = LocalFeedback.current
    var shakeCount by remember { mutableIntStateOf(0) }
    var confettiSeed by remember { mutableIntStateOf(0) }
    var noHints by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                GameEvent.Correct -> feedback.correct()
                GameEvent.Wrong -> { feedback.wrong(); shakeCount++ }
                GameEvent.Simplify -> shakeCount++
                is GameEvent.Bonus -> feedback.play(Sound.DIAMOND)
                is GameEvent.Finished -> if (e.celebrate) { feedback.play(Sound.LEVEL_UP); confettiSeed++ }
                GameEvent.NoHints -> noHints = true
            }
        }
    }
    val exit = { if (!s.finished && s.number > 1) confirmExit = true else onExit() }
    BackHandler(onBack = exit)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (s.loading) return@Box
        val summary = s.summary
        if (summary != null) {
            ResultsView(
                state = s,
                summary = summary,
                onPlayAgain = vm::restart,
                onNextLevel = s.level?.let { lvl -> { onNextLevel(lvl + 1) } },
                onExit = onExit,
            )
        } else {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                GameTopBar(s, onClose = exit)
                s.question?.let { q -> GameBody(s, q, vm, shakeCount) }
            }
        }
        if (confettiSeed > 0) Confetti(Modifier.fillMaxSize(), seed = confettiSeed)
    }

    if (confirmExit) {
        // Endless practice has no last question, so leaving it is how a player finishes: save and show the results.
        val endless = s.total == null && s.mode == GameMode.PRACTICE
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(if (endless) R.string.end_practice_title else R.string.quit_game_title)) },
            text = { Text(stringResource(if (endless) R.string.end_practice_body else R.string.quit_game_body)) },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; if (endless) vm.endPractice() else onExit() }) {
                    Text(stringResource(if (endless) R.string.end_practice else R.string.leave))
                }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.stay)) } },
        )
    }
    if (noHints) {
        AlertDialog(
            onDismissRequest = { noHints = false },
            text = { Text(stringResource(R.string.no_hints_left)) },
            confirmButton = { TextButton(onClick = { noHints = false }) { Text(stringResource(R.string.got_it)) } },
        )
    }
}

/** The time on a running clock, redrawn every frame while [running]. */
@Composable
private fun rememberNow(running: Boolean): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(running) {
        while (running) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    return now
}

@Composable
private fun GameTopBar(s: GameUiState, onClose: () -> Unit) {
    val now = rememberNow(s.timer != null || s.testDeadline != null)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(MinTouch)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
            }
            Text(
                if (s.total != null) stringResource(R.string.question_of, s.number, s.total) else stringResource(R.string.question_number, s.number),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            s.testDeadline?.let { deadline ->
                val left = ((deadline - now) / 1000).coerceAtLeast(0).toInt()
                Text(stringResource(R.string.test_time_left, stringResource(R.string.time_mm_ss, left / 60, left % 60)), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
            }
            if (s.mode != GameMode.TEST) {
                StreakChip(s.streak)
                Spacer(Modifier.width(6.dp))
                DiamondChip(s.diamonds)
            }
        }
        s.timer?.let { t ->
            val fraction = if (t.overtime) 0f else 1f - (now - t.startedAt).toFloat() / t.limitMs
            TimerBar(fraction, Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            if (t.overtime) {
                Text(stringResource(R.string.keep_typing), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}

@Composable
private fun GameBody(s: GameUiState, q: Question, vm: GameViewModel, shakeCount: Int) {
    val blankBounds = remember(q) { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 720.dp && maxWidth > maxHeight
        if (wide) {
            Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    QuestionCard(s, q, vm, shakeCount, blankBounds)
                    HelpRow(s, vm)
                    s.hint?.let { HintBubble(it.asString()) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    AnswerArea(s, q, vm, blankBounds)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    QuestionCard(s, q, vm, shakeCount, blankBounds)
                    HelpRow(s, vm)
                    s.hint?.let { HintBubble(it.asString()) }
                }
                Box(Modifier.widthIn(max = 560.dp).align(Alignment.CenterHorizontally).padding(bottom = 12.dp)) {
                    AnswerArea(s, q, vm, blankBounds)
                }
            }
        }
        AnimatedVisibility(
            visible = s.feedback != null || s.simplifyPrompt != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            when {
                s.feedback != null -> FeedbackPanel(s.feedback, onNext = vm::next)
                s.simplifyPrompt != null -> SimplifyPanel(s.simplifyPrompt)
            }
        }
    }
}

@Composable
private fun QuestionCard(s: GameUiState, q: Question, vm: GameViewModel, shakeCount: Int, blankBounds: androidx.compose.runtime.MutableState<Rect?>) {
    val feedback = LocalFeedback.current
    val resources = LocalResources.current
    Panel(Modifier.fillMaxWidth().padding(top = 8.dp).shake(shakeCount)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(q.instruction.asString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(
                onClick = { feedback.speak(resources.resolve(q.instruction) + ". " + spokenPrompt(q.prompt)) },
                modifier = Modifier.size(MinTouch),
            ) { Text("🔊", fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = resources.getString(R.string.speak) }) }
        }
        Spacer(Modifier.height(12.dp))
        val blank: @Composable () -> Unit = {
            val content = when (s.format) {
                AnswerFormat.TRUE_FALSE -> s.shownAnswer?.display()
                AnswerFormat.KEYPAD -> if (q.inputKind == InputKind.WHOLE || q.inputKind == InputKind.DECIMAL) {
                    ((if (s.entry.input.negative) "−" else "") + s.entry.input.whole).ifEmpty { null }
                } else null
                else -> s.feedback?.answer?.display()
            }
            BlankBox(
                fontSize = 40.sp,
                content = content,
                modifier = Modifier.onGloballyPositioned { blankBounds.value = it.boundsInRoot() },
            )
        }
        PromptView(q.prompt, Modifier.fillMaxWidth().heightIn(min = 96.dp), blank = blank)
        if (s.showVisual) {
            q.visual?.let { v ->
                Spacer(Modifier.height(12.dp))
                VisualView(v, Modifier.fillMaxWidth())
            }
        }
    }
}

internal fun spokenPrompt(prompt: Prompt): String = when (prompt) {
    is Prompt.Equation -> Speaker.forSpeech(prompt.tokens.joinToString(" ") {
        when (it) {
            is MathToken.Num -> it.text
            is MathToken.Op -> it.symbol
            is MathToken.Frac -> listOfNotNull(it.whole, "${it.numerator ?: "what"} over ${it.denominator ?: "what"}").joinToString(" and ")
            is MathToken.Power -> "${it.base} to the power of ${it.exponent}"
            is MathToken.Root -> "the square root of ${it.radicand}"
            is MathToken.Paren -> ""
            is MathToken.Symbol -> ""
            MathToken.Blank -> "what"
        }
    })
    is Prompt.Sequence -> prompt.terms.joinToString(", ") { it?.toString() ?: "what" }
    else -> ""
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HelpRow(s: GameUiState, vm: GameViewModel) {
    val q = s.question ?: return
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (s.hintsAllowed) {
            val label = stringResource(R.string.hint) + " · " + (s.freeHintsLeft + s.extraHints)
            HelpChip("💡 $label", enabled = s.hint == null && s.feedback == null, onClick = vm::useHint)
            if (s.format == AnswerFormat.CHOICE && s.options.size >= 4) {
                HelpChip("✂️ " + stringResource(R.string.fifty_fifty), enabled = s.removedOptions.isEmpty() && s.feedback == null, onClick = vm::fiftyFifty)
            }
        }
        if (q.visual != null && s.mode != GameMode.TEST) {
            HelpChip("🖼️ " + stringResource(if (s.showVisual) R.string.hide_picture else R.string.show_picture), enabled = true, onClick = vm::toggleVisual)
        }
    }
}

@Composable
private fun HelpChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = MinTouch)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1)
    }
}

@Composable
private fun HintBubble(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LocalGameColors.current.star.copy(alpha = 0.22f))
            .padding(14.dp)
            .popIn(text),
    ) {
        Text("💡", fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AnswerArea(s: GameUiState, q: Question, vm: GameViewModel, blankBounds: androidx.compose.runtime.MutableState<Rect?>) {
    val locked = s.feedback != null
    when (s.format) {
        AnswerFormat.KEYPAD -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (q.inputKind != InputKind.WHOLE && q.inputKind != InputKind.DECIMAL) {
                AnswerBoxes(q.inputKind, s.entry, vm::onFocusBox, Modifier.padding(bottom = 10.dp))
            }
            Keypad(
                q.inputKind,
                onKey = vm::onKey,
                onSubmit = vm::submitEntry,
                submitEnabled = !locked && s.entry.input.toAnswer(q.inputKind) != null,
            )
        }
        AnswerFormat.CHOICE -> ChoiceGrid(s, q, locked, vm::choose)
        AnswerFormat.TRUE_FALSE -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.is_this_true), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("✓ " + stringResource(R.string.true_label), { vm.judge(true) }, Modifier.weight(1f).height(96.dp), color = LocalGameColors.current.correct, enabled = !locked)
                BigButton("✗ " + stringResource(R.string.false_label), { vm.judge(false) }, Modifier.weight(1f).height(96.dp), color = LocalGameColors.current.wrong, enabled = !locked)
            }
        }
        AnswerFormat.TILES -> TileTray(s.options, locked, blankBounds.value, vm::choose)
    }
}

/** Marks the multiple-choice answers, for UI tests. */
const val CHOICE_TAG = "choice"

@Composable
private fun ChoiceGrid(s: GameUiState, q: Question, locked: Boolean, onChoose: (Answer) -> Unit) {
    val game = LocalGameColors.current
    val columns = 2
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        s.options.chunked(columns).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { col, option ->
                    val index = row * columns + col
                    val removed = index in s.removedOptions
                    val fb = s.feedback
                    val color = when {
                        fb != null && option == fb.answer -> game.correct
                        else -> MaterialTheme.colorScheme.surface
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 88.dp)
                            .graphicsLayer { alpha = if (removed) 0.2f else 1f }
                            .clip(RoundedCornerShape(22.dp))
                            .background(color)
                            .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                            .clickable(enabled = !locked && !removed, role = Role.Button) { onChoose(option) }
                            .testTag(CHOICE_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        val textColor = if (color == MaterialTheme.colorScheme.surface) MaterialTheme.colorScheme.onSurface else contentColorFor(color)
                        if (option is Answer.Option) {
                            Text(
                                stringResource(if (option.index == 0) R.string.left_group else R.string.right_group),
                                style = MaterialTheme.typography.titleLarge, color = textColor, textAlign = TextAlign.Center,
                            )
                        } else {
                            AnswerText(option.display(), 30.sp, textColor)
                        }
                    }
                }
            }
        }
    }
}

/** Number tiles to drag into the blank. A tap places a tile too, for anyone who can't drag. */
@Composable
private fun TileTray(options: List<Answer>, locked: Boolean, target: Rect?, onDrop: (Answer) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.drag_tile_here), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEach { option -> DraggableTile(option, locked, target, onDrop) }
        }
    }
}

@Composable
private fun DraggableTile(option: Answer, locked: Boolean, target: Rect?, onDrop: (Answer) -> Unit) {
    var offset by remember(option) { mutableStateOf(Offset.Zero) }
    var origin by remember(option) { mutableStateOf(Rect.Zero) }
    val color = MaterialTheme.colorScheme.tertiary
    val description = stringResource(R.string.cd_tile, option.display())
    Box(
        Modifier
            .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
            .onGloballyPositioned { if (offset == Offset.Zero) origin = it.boundsInRoot() }
            .sizeIn(minWidth = 88.dp, minHeight = 76.dp)
            .graphicsLayer { shadowElevation = if (offset != Offset.Zero) 16f else 4f }
            .clip(RoundedCornerShape(18.dp))
            .background(color)
            .semantics { contentDescription = description }
            .clickable(enabled = !locked, role = Role.Button) { onDrop(option) }
            .pointerInput(option, locked, target) {
                if (locked) return@pointerInput
                detectDragGestures(
                    onDragEnd = {
                        val centre = origin.center + offset
                        if (target != null && target.inflate(24f).contains(centre)) onDrop(option)
                        offset = Offset.Zero
                    },
                    onDragCancel = { offset = Offset.Zero },
                ) { change, drag ->
                    change.consume()
                    offset += drag
                }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnswerText(option.display(), 30.sp, contentColorFor(color))
    }
}

@Composable
private fun FeedbackPanel(fb: AnswerFeedback, onNext: () -> Unit) {
    val game = LocalGameColors.current
    val good = fb.verdict == Verdict.CORRECT
    val color = if (good) game.correct else game.wrong
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(3.dp, color, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (good) "🎉" else if (fb.timedOut) "⏰" else "🤔", fontSize = 34.sp, modifier = Modifier.popIn(fb))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (good) R.string.correct_title else if (fb.timedOut) R.string.time_up_title else R.string.wrong_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = color,
                )
                if (fb.streakBonus > 0) {
                    Text(stringResource(R.string.streak_bonus, fb.streak, fb.streakBonus) + " 💎", style = MaterialTheme.typography.titleMedium, color = game.diamond)
                }
            }
        }
        if (!good) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.the_answer_label), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                if (fb.answer is Answer.Option) {
                    Text(stringResource(if (fb.answer.index == 0) R.string.left_group else R.string.right_group), style = MaterialTheme.typography.titleLarge)
                } else {
                    AnswerText(fb.answer.display(), 28.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(fb.explanation.asString(), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(14.dp))
            BigButton(stringResource(R.string.got_it), onNext, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SimplifyPanel(given: Answer) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(LocalGameColors.current.warning)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.simplify_your_answer), style = MaterialTheme.typography.titleLarge, color = Color(0xFF1A1A1A))
        Text(stringResource(R.string.simplify_your_answer_body, given.display()), style = MaterialTheme.typography.bodyLarge, color = Color(0xFF1A1A1A))
    }
}
