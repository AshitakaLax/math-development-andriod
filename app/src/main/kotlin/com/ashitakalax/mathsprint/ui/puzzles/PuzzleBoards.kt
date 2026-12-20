package com.ashitakalax.mathsprint.ui.puzzles

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.data.audio.Sound
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.puzzle.Brick
import com.ashitakalax.mathsprint.domain.puzzle.EquationGrid
import com.ashitakalax.mathsprint.domain.puzzle.GridCell
import com.ashitakalax.mathsprint.domain.puzzle.TargetCheck
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.BlankBox
import com.ashitakalax.mathsprint.ui.components.KeyButton
import com.ashitakalax.mathsprint.ui.components.MathTokens
import com.ashitakalax.mathsprint.ui.components.MinTouch
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.TimerBar
import com.ashitakalax.mathsprint.ui.components.ToggleChip
import com.ashitakalax.mathsprint.ui.components.contentColorFor
import com.ashitakalax.mathsprint.ui.components.shake
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import kotlinx.coroutines.delay

/** The board for whichever puzzle [game] is. */
@Composable
fun PuzzleBoard(game: PuzzleGame) {
    when (game) {
        is SlidingGame -> SlidingBoard(game)
        is SudokuGame -> SudokuBoard(game)
        is OperatorGame -> OperatorBoard(game)
        is TrueFalseGame -> TrueFalseBoard(game)
        is MemoryGame -> MemoryBoardView(game)
        is SequenceGame -> SequenceBoard(game)
        is BalanceGame -> BalanceBoard(game)
        is TargetGame -> TargetBoard(game)
        is BubbleGame -> BubbleBoard(game)
        is PyramidGame -> PyramidBoard(game)
        is GridGame -> GridBoard(game)
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces

/** Digits for typing a whole number, with an optional minus key and a Check key. */
@Composable
private fun NumberPad(text: String, onText: (String) -> Unit, onCheck: () -> Unit, checkEnabled: Boolean, allowMinus: Boolean = false) {
    val feedback = LocalFeedback.current
    fun press(t: String) {
        feedback.tap()
        onText(t)
    }
    Column(Modifier.fillMaxWidth().widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(listOf(7, 8, 9), listOf(4, 5, 6), listOf(1, 2, 3)).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d ->
                    KeyButton("$d", { press(if (text == "0") "$d" else if (text.length >= 5) text else text + d) }, Modifier.weight(1f))
                }
                when (r) {
                    0 -> KeyButton("⌫", { press(text.dropLast(1)) }, Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer, contentDescription = stringResource(R.string.keypad_delete))
                    1 -> KeyButton(
                        "±", { press(if (text.startsWith("-")) text.drop(1) else "-$text") }, Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.secondaryContainer, enabled = allowMinus, contentDescription = stringResource(R.string.keypad_minus),
                    )
                    else -> KeyButton("0", { press(if (text == "0" || text.length >= 5) text else text + "0") }, Modifier.weight(1f))
                }
            }
        }
        BigButton(stringResource(R.string.check), onCheck, Modifier.fillMaxWidth(), color = LocalGameColors.current.correct, enabled = checkEnabled)
    }
}

/** A typed number as it reads, with a proper minus sign. */
private fun shown(text: String) = text.replace("-", Symbols.MINUS)

@Composable
private fun RoundHeader(round: Int, rounds: Int, correct: Int) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.puzzle_round_of, round + 1, rounds), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("✅ $correct", style = MaterialTheme.typography.titleMedium)
    }
}

/** Right or wrong after a round, with what the answer was and a Next button. */
@Composable
private fun RoundResult(right: Boolean, detail: String?, onNext: () -> Unit) {
    val game = LocalGameColors.current
    Panel(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            stringResource(if (right) R.string.correct_title else R.string.wrong_title),
            style = MaterialTheme.typography.titleLarge,
            color = if (right) game.correct else game.wrong,
        )
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.next), onNext, Modifier.fillMaxWidth())
    }
}

@Composable
private fun HelpText(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(bottom = 12.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ---------------------------------------------------------------------------------------------
// Sliding puzzle

@Composable
private fun SlidingBoard(game: SlidingGame) {
    val feedback = LocalFeedback.current
    val puzzle = game.puzzle
    val size = game.size
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.moves_count, game.moves), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().widthIn(max = 480.dp).aspectRatio(1f)) {
            val cell = maxWidth / size
            val density = LocalDensity.current
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
            puzzle.tiles.forEachIndexed { index, value ->
                if (value == 0) return@forEachIndexed
                key(value) {
                    val target = with(density) { IntOffset((cell * (index % size)).roundToPx(), (cell * (index / size)).roundToPx()) }
                    val offset by animateIntOffsetAsState(target, spring(stiffness = 900f), label = "tile")
                    val home = value - 1 == index
                    Box(
                        Modifier
                            .offset { offset }
                            .size(cell)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (home) puzzleColor(game.type) else MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) {
                                if (game.tap(puzzle.tiles.indexOf(value))) feedback.tap()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "$value",
                            fontSize = if (size >= 5) 22.sp else 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (home) contentColorFor(puzzleColor(game.type)) else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sudoku

@Composable
private fun SudokuBoard(game: SudokuGame) {
    val feedback = LocalFeedback.current
    val shape = game.puzzle.shape
    val n = shape.size
    val conflicts = game.conflicts
    val selected = game.selected
    val selectedValue = game.grid.getOrNull(selected) ?: 0
    val lineColor = MaterialTheme.colorScheme.onSurface
    val thin = MaterialTheme.colorScheme.outlineVariant
    val game0 = LocalGameColors.current
    var shakeCount by remember { mutableIntStateOf(0) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(stringResource(R.string.mistakes_count, game.mistakes), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.hints_used_count, game.hints), style = MaterialTheme.typography.titleMedium)
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .aspectRatio(1f)
                .shake(shakeCount)
                .background(MaterialTheme.colorScheme.surface)
                .drawBehind {
                    val step = size.width / n
                    for (i in 0..n) {
                        val vertical = i % shape.boxCols == 0
                        val horizontal = i % shape.boxRows == 0
                        drawLine(if (vertical) lineColor else thin, Offset(i * step, 0f), Offset(i * step, size.height), if (vertical) 3.dp.toPx() else 1.dp.toPx())
                        drawLine(if (horizontal) lineColor else thin, Offset(0f, i * step), Offset(size.width, i * step), if (horizontal) 3.dp.toPx() else 1.dp.toPx())
                    }
                },
        ) {
            val cell = maxWidth / n
            Column {
                for (r in 0 until n) {
                    Row {
                        for (c in 0 until n) {
                            val index = r * n + c
                            val value = game.grid[index]
                            val related = selected >= 0 && (shape.row(selected) == r || shape.col(selected) == c || shape.box(selected) == shape.box(index))
                            val background = when {
                                index == selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                index in conflicts -> game0.wrong.copy(alpha = 0.25f)
                                value != 0 && value == selectedValue -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                related -> MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                                else -> Color.Transparent
                            }
                            val description = stringResource(R.string.cd_cell, r + 1, c + 1, if (value == 0) stringResource(R.string.cd_empty) else "$value")
                            Box(
                                Modifier
                                    .size(cell)
                                    .background(background)
                                    .clickable(role = Role.Button) { game.select(index) }
                                    .semantics { contentDescription = description },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (value != 0) {
                                    Text(
                                        "$value",
                                        fontSize = if (n == 9) 22.sp else 30.sp,
                                        fontWeight = if (game.isGiven(index)) FontWeight.Black else FontWeight.Medium,
                                        color = when {
                                            index in conflicts && !game.isGiven(index) -> game0.wrong
                                            game.isGiven(index) -> MaterialTheme.colorScheme.onSurface
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                    )
                                } else if (game.notes[index].isNotEmpty()) {
                                    Notes(game.notes[index], shape.boxCols, n)
                                }
                            }
                        }
                    }
                }
            }
        }
        game.hint?.let { hint ->
            Panel(Modifier.fillMaxWidth().padding(top = 12.dp), padding = 12.dp) { Text("💡 " + hint.asString(), style = MaterialTheme.typography.bodyLarge) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..n).forEach { d ->
                KeyButton(
                    "$d",
                    {
                        feedback.tap()
                        if (!game.enter(d)) {
                            feedback.wrong()
                            shakeCount++
                        }
                    },
                    Modifier.weight(1f).sizeIn(minWidth = 0.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleChip("✏️ " + stringResource(R.string.puzzle_notes), game.notesMode, { game.notesMode = it }, Modifier.weight(1f))
            SecondaryButton(stringResource(R.string.erase), { game.enter(0) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("↶ " + stringResource(R.string.undo), game::undo, Modifier.weight(1f))
            SecondaryButton("💡 " + stringResource(R.string.hint), game::useHint, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Notes(notes: Set<Int>, columns: Int, n: Int) {
    val rows = (n + columns - 1) / columns
    Column(Modifier.fillMaxSize().padding(2.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (c in 0 until columns) {
                    val d = r * columns + c + 1
                    Text(if (d in notes) "$d" else " ", fontSize = if (n == 9) 9.sp else 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Missing operator

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OperatorBoard(game: OperatorGame) {
    val feedback = LocalFeedback.current
    val round = game.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundHeader(game.round, game.rounds, game.correct)
        HelpText(stringResource(R.string.puzzle_operator_help))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val big = 34.sp
            if (round.grouped) Text("(", fontSize = big)
            Text("${round.numbers[0]}", fontSize = big, fontWeight = FontWeight.Bold)
            round.numbers.drop(1).forEachIndexed { i, number ->
                val op = game.chosen[i]
                KeyButton(
                    op?.symbol ?: "?",
                    {
                        feedback.tap()
                        game.cycle(i)
                    },
                    Modifier.size(64.dp),
                    color = if (op == null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    enabled = game.result == null,
                )
                Text("$number", fontSize = big, fontWeight = FontWeight.Bold)
                if (round.grouped && i == 0) Text(")", fontSize = big)
            }
            Text("${Symbols.EQUALS} ${round.result}", fontSize = big, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(20.dp))
        val result = game.result
        if (result == null) {
            BigButton(
                stringResource(R.string.check),
                { if (game.check()) feedback.correct() else feedback.wrong() },
                Modifier.fillMaxWidth(),
                color = LocalGameColors.current.correct,
                enabled = game.complete,
            )
        } else {
            val way = buildString {
                if (round.grouped) append("(")
                append(round.numbers[0])
                round.numbers.drop(1).forEachIndexed { i, number ->
                    append(" ${round.solution[i].symbol} $number")
                    if (round.grouped && i == 0) append(")")
                }
                append(" ${Symbols.EQUALS} ${round.result}")
            }
            RoundResult(result, if (result) null else stringResource(R.string.puzzle_one_way, way), game::next)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// True or false, against the clock

@Composable
private fun TrueFalseBoard(game: TrueFalseGame) {
    val feedback = LocalFeedback.current
    val colors = LocalGameColors.current
    val round = game.current
    var fraction by remember(game.round) { mutableFloatStateOf(1f) }
    LaunchedEffect(game.round, game.result) {
        if (game.result != null) {
            delay(if (game.result == true) 700 else 1_600)
            game.next()
            return@LaunchedEffect
        }
        val total = game.secondsPerRound * 1000f
        val start = withFrameMillis { it }
        while (true) {
            val elapsed = withFrameMillis { it } - start
            fraction = 1f - elapsed / total
            if (elapsed >= total) {
                feedback.wrong()
                game.timeOut()
                break
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundHeader(game.round, game.rounds, game.correct)
        TimerBar(if (game.result == null) fraction else 0f, Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.is_this_true), style = MaterialTheme.typography.titleMedium)
        Box(Modifier.fillMaxWidth().heightIn(min = 140.dp), contentAlignment = Alignment.Center) {
            MathTokens(round.tokens, fontSize = 40.sp)
        }
        val result = game.result
        if (result != null) {
            Text(
                stringResource(if (result) R.string.correct_title else R.string.wrong_title),
                style = MaterialTheme.typography.titleLarge,
                color = if (result) colors.correct else colors.wrong,
            )
            if (!round.isTrue) Text(stringResource(R.string.puzzle_correct_answer, round.correctAnswer), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(
                "✓ " + stringResource(R.string.true_label),
                { if (game.answer(true)) feedback.correct() else feedback.wrong() },
                Modifier.weight(1f).heightIn(min = 88.dp),
                color = colors.correct,
                enabled = result == null,
            )
            BigButton(
                "✗ " + stringResource(R.string.false_label),
                { if (game.answer(false)) feedback.correct() else feedback.wrong() },
                Modifier.weight(1f).heightIn(min = 88.dp),
                color = colors.wrong,
                enabled = result == null,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Memory match

@Composable
private fun MemoryBoardView(game: MemoryGame) {
    val feedback = LocalFeedback.current
    val board = game.board
    val color = puzzleColor(game.type)
    LaunchedEffect(game.faceUp) {
        if (game.waiting) {
            delay(1_000)
            game.hideMiss()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.moves_count, game.attempts), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
        Column(Modifier.fillMaxWidth().widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0 until board.rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0 until board.columns) {
                        val index = r * board.columns + c
                        val card = board.cards[index]
                        val up = index in game.faceUp || index in game.matched
                        val matched = index in game.matched
                        val flip by animateFloatAsState(if (up) 180f else 0f, tween(300), label = "card")
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(0.8f)
                                .graphicsLayer {
                                    rotationY = flip
                                    cameraDistance = 12f * density
                                    alpha = if (matched) 0.55f else 1f
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (flip > 90f) MaterialTheme.colorScheme.surface else color)
                                .border(2.dp, if (matched) LocalGameColors.current.correct else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clickable(enabled = !up, role = Role.Button) {
                                    when (game.flip(index)) {
                                        true -> feedback.correct()
                                        false -> feedback.wrong()
                                        null -> feedback.tap()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (flip > 90f) {
                                Box(Modifier.graphicsLayer { rotationY = 180f }.padding(4.dp), contentAlignment = Alignment.Center) {
                                    MathTokens(card.tokens, fontSize = if (card.isExpression) 18.sp else 24.sp)
                                }
                            } else {
                                Text("?", fontSize = 30.sp, fontWeight = FontWeight.Black, color = contentColorFor(color))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sequence detective

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SequenceBoard(game: SequenceGame) {
    val feedback = LocalFeedback.current
    val round = game.current
    // Which answer each blank in the sequence is, in order.
    val blanks = round.terms.withIndex().filter { it.value == null }.map { it.index }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundHeader(game.round, game.rounds, game.correct)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            round.terms.forEachIndexed { i, term ->
                if (term != null) {
                    Text(shown(term.toString()), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                } else {
                    val slot = blanks.indexOf(i)
                    val result = game.result
                    val text = if (result == false) shown(round.answers[slot].toString()) else shown(game.entries[slot])
                    BlankBox(
                        30.sp,
                        text.ifEmpty { null },
                        highlighted = result == null && slot == game.focus,
                        modifier = Modifier.clickable(enabled = result == null, role = Role.Button) { game.focus = slot },
                    )
                }
                if (i < round.terms.size - 1) Text(",", fontSize = 30.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        val result = game.result
        if (result == null) {
            NumberPad(
                game.entries[game.focus],
                { game.type(it) },
                onCheck = { if (game.check()) feedback.correct() else feedback.wrong() },
                checkEnabled = game.complete,
                allowMinus = true,
            )
            if (blanks.size > 1) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(stringResource(R.string.keypad_next_box), { game.focus = (game.focus + 1) % blanks.size }, Modifier.fillMaxWidth())
            }
        } else {
            RoundResult(result, stringResource(R.string.puzzle_rule_was, round.rule.asString()), game::next)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Balance scale

@Composable
private fun BalanceBoard(game: BalanceGame) {
    val feedback = LocalFeedback.current
    val round = game.current
    val unknownLeft = round.left.any { it is MathToken.Symbol || it == MathToken.Blank }
    val guess = game.lastGuess
    val tiltTarget = when {
        game.result == true || guess == null -> 0f
        (guess > round.answer) == unknownLeft -> -10f
        else -> 10f
    }
    val tilt by animateFloatAsState(tiltTarget, spring(dampingRatio = 0.4f, stiffness = 120f), label = "tilt")
    val blank: @Composable () -> Unit = { BlankBox(26.sp, shown(game.entry).ifEmpty { null }) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundHeader(game.round, game.rounds, game.correct)
        HelpText(stringResource(R.string.puzzle_balance_help))
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.BottomCenter) {
            // The stand.
            Box(Modifier.width(12.dp).height(120.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.outline))
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 20.dp).rotate(tilt),
                verticalAlignment = Alignment.Bottom,
            ) {
                Pan(round.left, blank, Modifier.weight(1f))
                Spacer(Modifier.width(16.dp))
                Pan(round.right, blank, Modifier.weight(1f))
            }
        }
        if (round.symbol != "?") {
            Text("${round.symbol} ${Symbols.EQUALS} ${shown(game.entry).ifEmpty { "?" }}", fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
        }
        val result = game.result
        if (result == null) {
            NumberPad(game.entry, { game.entry = it }, onCheck = { if (game.check()) feedback.correct() else feedback.wrong() }, checkEnabled = game.entry.toIntOrNull() != null)
        } else {
            RoundResult(result, if (result) null else stringResource(R.string.puzzle_correct_answer, round.answer.toString()), game::next)
        }
    }
}

@Composable
private fun Pan(tokens: List<MathToken>, blank: @Composable () -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(bottom = 4.dp), contentAlignment = Alignment.BottomCenter) {
            MathTokens(tokens, fontSize = 26.sp, blank = blank)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.outline))
    }
}

// ---------------------------------------------------------------------------------------------
// Target number

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetBoard(game: TargetGame) {
    val feedback = LocalFeedback.current
    val round = game.current
    val colors = LocalGameColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundHeader(game.round, game.rounds, game.correct)
        Text(stringResource(R.string.puzzle_target, round.target), fontSize = 40.sp, fontWeight = FontWeight.Black, color = puzzleColor(game.type))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(vertical = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(game.expression.ifEmpty { " " }, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        when (val check = game.check) {
            is TargetCheck.WrongValue -> Text(stringResource(R.string.puzzle_target_wrong, check.value, round.target), color = colors.wrong)
            TargetCheck.UnknownNumber -> Text(stringResource(R.string.puzzle_target_unknown), color = colors.wrong)
            TargetCheck.TileReused -> Text(stringResource(R.string.puzzle_target_reused), color = colors.wrong)
            TargetCheck.Invalid -> Text(stringResource(R.string.puzzle_target_invalid), color = colors.wrong)
            TargetCheck.Correct, null -> Unit
        }
        val result = game.result
        if (result == null) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                round.tiles.forEachIndexed { i, tile ->
                    val used = i in game.usedTiles
                    KeyButton(
                        "$tile",
                        {
                            feedback.tap()
                            game.add(TargetPiece("$tile", i))
                        },
                        Modifier.size(72.dp),
                        color = puzzleColor(game.type),
                        enabled = !used,
                        contentDescription = stringResource(R.string.cd_tile, "$tile"),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Symbols.PLUS, Symbols.MINUS, Symbols.TIMES, Symbols.DIVIDE, "(", ")").forEach { op ->
                    KeyButton(op, {
                        feedback.tap()
                        game.add(TargetPiece(op))
                    }, Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("⌫", game::delete, Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.puzzle_clear), game::clear, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            BigButton(
                stringResource(R.string.check),
                {
                    if (game.submit() == TargetCheck.Correct) feedback.correct() else feedback.wrong()
                },
                Modifier.fillMaxWidth(),
                color = colors.correct,
                enabled = game.pieces.isNotEmpty(),
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(stringResource(R.string.puzzle_show_way), game::showWay, Modifier.fillMaxWidth())
        } else {
            RoundResult(result, game.shownWay?.let { stringResource(R.string.puzzle_one_way, it) }, game::next)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Bubble pop

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BubbleBoard(game: BubbleGame) {
    val feedback = LocalFeedback.current
    val bubbles = game.bubbles
    var wrongShake by remember { mutableIntStateOf(0) }
    var wrongIndex by remember { mutableIntStateOf(-1) }
    val transition = rememberInfiniteTransition(label = "bob")
    val phase by transition.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(4_000), RepeatMode.Restart), label = "phase")
    val palette = listOf(Color(0xFF3AA0FF), Color(0xFFFF6FB5), Color(0xFF2BB673), Color(0xFFFFB020), Color(0xFF8B5CF6))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(bubbles.rule.text.asString(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            if (game.left > 0) stringResource(R.string.puzzle_bubbles_left, game.left) else stringResource(R.string.puzzle_all_found),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Text(stringResource(R.string.mistakes_count, game.mistakes), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            bubbles.numbers.forEachIndexed { i, n ->
                val popped = i in game.popped
                val held = game.held == i
                val color = palette[i % palette.size]
                val bob = kotlin.math.sin(phase + i * 0.9f) * 5f
                Box(
                    Modifier
                        .size(76.dp)
                        .graphicsLayer {
                            translationY = bob * density
                            alpha = if (popped) 0f else 1f
                            scaleX = if (held) 1.12f else 1f
                            scaleY = if (held) 1.12f else 1f
                        }
                        .then(if (i == wrongIndex) Modifier.shake(wrongShake) else Modifier)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.85f))
                        .border(if (held) 4.dp else 2.dp, if (held) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.7f), CircleShape)
                        .clickable(enabled = !popped, role = Role.Button) {
                            if (game.pop(i)) {
                                feedback.play(Sound.POP)
                            } else {
                                feedback.wrong()
                                wrongIndex = i
                                wrongShake++
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$n", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Number pyramid

@Composable
private fun PyramidBoard(game: PyramidGame) {
    val feedback = LocalFeedback.current
    val pyramid = game.pyramid
    val colors = LocalGameColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HelpText(stringResource(R.string.puzzle_pyramid_help))
        BoxWithConstraints(Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
            val brick: Dp = (maxWidth / pyramid.base).coerceAtMost(96.dp)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                for (row in pyramid.rows - 1 downTo 0) {
                    Row {
                        for (i in 0 until pyramid.bricksInRow(row)) {
                            val b = Brick(row, i)
                            val hidden = b in pyramid.hidden
                            val chosen = game.selected == b
                            val wrong = b in game.wrong
                            Box(
                                Modifier
                                    .size(brick, 56.dp)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            wrong -> colors.wrong.copy(alpha = 0.3f)
                                            chosen -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                            hidden -> MaterialTheme.colorScheme.surface
                                            else -> puzzleColor(game.type).copy(alpha = 0.75f)
                                        },
                                    )
                                    .border(2.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    .clickable(enabled = hidden, role = Role.Button) { game.selected = b },
                                contentAlignment = Alignment.Center,
                            ) {
                                val text = if (hidden) game.answers[b].orEmpty().ifEmpty { "?" } else "${pyramid.values[b]}"
                                Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (game.wrong.isNotEmpty()) Text(stringResource(R.string.puzzle_wrong_entries), color = colors.wrong, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))
        val brick = game.selected
        NumberPad(
            brick?.let { game.answers[it] }.orEmpty(),
            { game.type(it) },
            onCheck = { if (game.check()) feedback.correct() else feedback.wrong() },
            checkEnabled = game.complete,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Equation grid

@Composable
private fun GridBoard(game: GridGame) {
    val feedback = LocalFeedback.current
    val grid = game.grid
    val ops = grid.ops
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HelpText(stringResource(R.string.puzzle_grid_help))
        // A □ B = C
        // □   □
        // D □ E = F
        // =   =
        // G   H
        val layout: List<List<Any?>> = listOf(
            listOf(GridCell.A, ops[0].symbol, GridCell.B, Symbols.EQUALS, GridCell.C),
            listOf(ops[2].symbol, null, ops[3].symbol, null, null),
            listOf(GridCell.D, ops[1].symbol, GridCell.E, Symbols.EQUALS, GridCell.F),
            listOf(Symbols.EQUALS, null, Symbols.EQUALS, null, null),
            listOf(GridCell.G, null, GridCell.H, null, null),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            layout.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { item ->
                        when (item) {
                            is GridCell -> GridValue(game, grid, item)
                            is String -> Box(Modifier.size(MinTouch), contentAlignment = Alignment.Center) { Text(item, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
                            else -> Spacer(Modifier.size(MinTouch))
                        }
                    }
                }
            }
        }
        if (game.wrong.isNotEmpty()) Text(stringResource(R.string.puzzle_wrong_entries), color = LocalGameColors.current.wrong, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))
        NumberPad(
            game.selected?.let { game.answers[it] }.orEmpty(),
            { game.type(it) },
            onCheck = { if (game.check()) feedback.correct() else feedback.wrong() },
            checkEnabled = game.complete,
        )
    }
}

@Composable
private fun GridValue(game: GridGame, grid: EquationGrid, cell: GridCell) {
    val hidden = cell in grid.hidden
    val chosen = game.selected == cell
    val wrong = cell in game.wrong
    val colors = LocalGameColors.current
    Box(
        Modifier
            .size(MinTouch)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    wrong -> colors.wrong.copy(alpha = 0.3f)
                    chosen -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    hidden -> MaterialTheme.colorScheme.surface
                    else -> puzzleColor(game.type).copy(alpha = 0.7f)
                },
            )
            .border(2.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(enabled = hidden, role = Role.Button) { game.selected = cell },
        contentAlignment = Alignment.Center,
    ) {
        val text = if (hidden) game.answers[cell].orEmpty().ifEmpty { "?" } else "${grid.values[cell]}"
        Text(text, fontSize = if (text.length > 2) 18.sp else 24.sp, fontWeight = FontWeight.Bold)
    }
}
