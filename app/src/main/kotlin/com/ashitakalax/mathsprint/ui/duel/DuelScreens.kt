package com.ashitakalax.mathsprint.ui.duel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.display
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.AnswerText
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ChoiceRow
import com.ashitakalax.mathsprint.ui.components.Confetti
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.PromptView
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.components.SwitchRow
import com.ashitakalax.mathsprint.ui.components.ToggleChip
import com.ashitakalax.mathsprint.ui.components.contentColorFor
import com.ashitakalax.mathsprint.ui.components.shake
import com.ashitakalax.mathsprint.ui.navigation.DuelRoute
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import com.ashitakalax.mathsprint.ui.theme.topicColor
import com.ashitakalax.mathsprint.ui.topics.difficultyName
import com.ashitakalax.mathsprint.ui.topics.topicName
import kotlinx.coroutines.delay

private val PlayerOneColor = Color(0xFF3B82F6)
private val PlayerTwoColor = Color(0xFFFF6B4A)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuelSetupScreen(onStart: (DuelRoute) -> Unit, onBack: () -> Unit) {
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    var chosen by rememberSaveable { mutableStateOf(setOf(Topic.ADDITION.name, Topic.SUBTRACTION.name)) }
    var handicap by rememberSaveable { mutableStateOf(false) }
    var one by rememberSaveable { mutableStateOf(Difficulty.ELEMENTARY) }
    var two by rememberSaveable { mutableStateOf(Difficulty.ELEMENTARY) }
    var sprint by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableIntStateOf(10) }
    var faceToFace by rememberSaveable { mutableStateOf(!tablet) }
    ScreenScaffold(stringResource(R.string.duel_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionTitle(stringResource(R.string.pick_topics))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Topic.entries.forEach { t ->
                    ToggleChip(t.emoji + "  " + topicName(t), t.name in chosen, { on -> chosen = if (on) chosen + t.name else chosen - t.name }, color = topicColor(t))
                }
            }
            SectionTitle(stringResource(R.string.duel_goal))
            ChoiceRow(
                listOf(false, true),
                sprint,
                { if (it) stringResource(R.string.duel_sprint, SPRINT_SECONDS) else stringResource(R.string.duel_first_to, target) },
                { sprint = it },
            )
            if (!sprint) {
                Spacer(Modifier.height(8.dp))
                ChoiceRow(listOf(5, 10, 15), target, { "$it" }, { target = it })
            }
            SectionTitle(stringResource(R.string.difficulty))
            SwitchRow(stringResource(R.string.duel_handicap), handicap, { handicap = it })
            if (handicap) {
                Text(stringResource(R.string.duel_player_one), color = PlayerOneColor, style = MaterialTheme.typography.titleMedium)
                ChoiceRow(Difficulty.entries, one, { difficultyName(it) }, { one = it })
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.duel_player_two), color = PlayerTwoColor, style = MaterialTheme.typography.titleMedium)
                ChoiceRow(Difficulty.entries, two, { difficultyName(it) }, { two = it })
            } else {
                ChoiceRow(Difficulty.entries, one, { difficultyName(it) }, { one = it })
            }
            SectionTitle(stringResource(R.string.duel_layout))
            ChoiceRow(
                listOf(true, false),
                faceToFace,
                { stringResource(if (it) R.string.duel_face_to_face else R.string.duel_side_by_side) },
                { faceToFace = it },
            )
            if (chosen.isEmpty()) {
                Text(stringResource(R.string.choose_at_least_one_topic), color = LocalGameColors.current.wrong, modifier = Modifier.padding(top = 12.dp))
            }
            Spacer(Modifier.height(20.dp))
            BigButton(
                stringResource(R.string.start),
                {
                    onStart(
                        DuelRoute(
                            topics = Topic.entries.filter { it.name in chosen }.joinToString(",") { it.name },
                            difficultyOne = one.name,
                            difficultyTwo = (if (handicap) two else one).name,
                            target = target,
                            sprintSeconds = if (sprint) SPRINT_SECONDS else 0,
                            faceToFace = faceToFace,
                        ),
                    )
                },
                Modifier.fillMaxWidth(),
                enabled = chosen.isNotEmpty(),
                leading = "⚔️",
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private const val SPRINT_SECONDS = 60

@Composable
fun DuelScreen(onExit: () -> Unit, vm: DuelViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val feedback = LocalFeedback.current
    val shakes = remember { mutableStateOf(listOf(0, 0)) }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is DuelEvent.Play -> feedback.play(event.sound)
                is DuelEvent.Answered -> if (event.right) {
                    feedback.correct()
                } else {
                    feedback.wrong()
                    shakes.value = shakes.value.toMutableList().also { it[event.player]++ }
                }
            }
        }
    }
    BackHandler(onBack = onExit)
    val now by produceNow(state.phase == DuelPhase.PLAYING)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (state.faceToFace) {
            Column(Modifier.fillMaxSize()) {
                PlayerHalf(1, state, now, shakes.value[1], vm, Modifier.weight(1f).fillMaxWidth().rotate(180f))
                MiddleBar(state, now, onExit)
                PlayerHalf(0, state, now, shakes.value[0], vm, Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                MiddleBar(state, now, onExit)
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    PlayerHalf(0, state, now, shakes.value[0], vm, Modifier.weight(1f).fillMaxHeight())
                    Box(Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                    PlayerHalf(1, state, now, shakes.value[1], vm, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        if (state.phase == DuelPhase.COUNTDOWN) CountdownOverlay(state.countdown)
        if (state.phase == DuelPhase.FINISHED) {
            if (state.winner != null) Confetti(Modifier.fillMaxSize(), seed = state.round)
            FinishOverlay(state, onRematch = vm::start, onExit = onExit)
        }
    }
}

/** The wall clock, ticking every frame while [running], for lockouts and the sprint timer. */
@Composable
private fun produceNow(running: Boolean): androidx.compose.runtime.State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (running) {
            now.longValue = System.currentTimeMillis()
            delay(50)
        }
    }
    return now
}

@Composable
private fun PlayerHalf(index: Int, state: DuelUiState, now: Long, shake: Int, vm: DuelViewModel, modifier: Modifier) {
    val player = state.players[index]
    val color = if (index == 0) PlayerOneColor else PlayerTwoColor
    val locked = now < player.lockedUntil
    val playing = state.phase == DuelPhase.PLAYING
    Box(modifier.background(color.copy(alpha = 0.08f)).padding(12.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (index == 0) R.string.duel_player_one else R.string.duel_player_two),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = color,
                )
                Text("${player.score}", fontSize = 32.sp, fontWeight = FontWeight.Black, color = color)
            }
            val q = player.question
            if (q != null) {
                Box(Modifier.weight(1f).fillMaxWidth().shake(shake), contentAlignment = Alignment.Center) {
                    PromptView(q.prompt, fontSize = 34.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    player.options.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { option ->
                                val tapped = option == player.lastTap
                                val game = LocalGameColors.current
                                val background = when {
                                    tapped && !player.lastWasRight && locked -> game.wrong
                                    else -> MaterialTheme.colorScheme.surface
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 64.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(background)
                                        .border(2.dp, color.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                                        .clickable(enabled = playing && !locked, role = Role.Button) { vm.answer(index, option) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val textColor = if (background == MaterialTheme.colorScheme.surface) MaterialTheme.colorScheme.onSurface else contentColorFor(background)
                                    OptionLabel(option, textColor)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (locked && playing) {
            Box(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f)).padding(16.dp),
            ) {
                Text(stringResource(R.string.duel_wait), color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun OptionLabel(option: Answer, color: Color) {
    if (option is Answer.Option) {
        Text(
            stringResource(if (option.index == 0) R.string.left_group else R.string.right_group),
            color = color,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    } else {
        AnswerText(option.display(), 26.sp, color)
    }
}

/** The tug-of-war rope between the players, with the sprint clock and a way out. */
@Composable
private fun MiddleBar(state: DuelUiState, now: Long, onExit: () -> Unit) {
    val tug by animateFloatAsState(state.tug, spring(stiffness = 300f), label = "tug")
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onExit),
            contentAlignment = Alignment.Center,
        ) { Text("✕", fontSize = 22.sp) }
        BoxWithConstraints(Modifier.weight(1f).height(28.dp).padding(horizontal = 8.dp)) {
            // Player 1's colour fills from the left as they pull ahead; player 2's from the right.
            val share = ((1f - tug) / 2f).coerceIn(0.03f, 0.97f)
            Row(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))) {
                Box(Modifier.weight(share).fillMaxHeight().background(PlayerOneColor))
                Box(Modifier.weight(1f - share).fillMaxHeight().background(PlayerTwoColor))
            }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * share - 14.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
            )
        }
        val label = if (state.sprintSeconds > 0) {
            val left = if (state.phase == DuelPhase.PLAYING) ((state.endsAt - now).coerceAtLeast(0) / 1000).toInt() else state.sprintSeconds
            stringResource(R.string.seconds_short, left)
        } else {
            stringResource(R.string.duel_first_to, state.target)
        }
        Text(label, Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CountdownOverlay(n: Int) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        Text(
            if (n > 0) "$n" else stringResource(R.string.duel_go),
            fontSize = 120.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
        )
    }
}

@Composable
private fun FinishOverlay(state: DuelUiState, onRematch: () -> Unit, onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val winner = state.winner
            Text(if (winner == null) "🤝" else "🏆", fontSize = 64.sp)
            val name = when (winner) {
                0 -> stringResource(R.string.duel_player_one)
                1 -> stringResource(R.string.duel_player_two)
                else -> null
            }
            Text(
                if (name == null) stringResource(R.string.duel_draw) else stringResource(R.string.duel_wins, name),
                style = MaterialTheme.typography.headlineMedium,
                color = when (winner) {
                    0 -> PlayerOneColor
                    1 -> PlayerTwoColor
                    else -> MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
            )
            Text("${state.players[0].score} – ${state.players[1].score}", fontSize = 36.sp, fontWeight = FontWeight.Bold)
            state.record?.let { record ->
                if (record.diamonds > 0) Text(pluralStringResource(R.plurals.results_diamonds, record.diamonds, record.diamonds), style = MaterialTheme.typography.titleMedium)
                record.newBadges.forEach { badge ->
                    Text(badge.emoji + " " + stringResource(R.string.results_new_badge, com.ashitakalax.mathsprint.domain.text.UiText(badge.title).asString()))
                }
            }
            Spacer(Modifier.height(16.dp))
            BigButton(stringResource(R.string.duel_rematch), onRematch, Modifier.fillMaxWidth(), leading = "🔁")
            Spacer(Modifier.height(8.dp))
            SecondaryButton(stringResource(R.string.home), onExit, Modifier.fillMaxWidth())
        }
    }
}
