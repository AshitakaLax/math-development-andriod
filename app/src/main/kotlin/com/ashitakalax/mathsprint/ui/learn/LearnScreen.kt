package com.ashitakalax.mathsprint.ui.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.generator.GeneratorOptions
import com.ashitakalax.mathsprint.domain.learn.Flashcard
import com.ashitakalax.mathsprint.domain.learn.Flashcards
import com.ashitakalax.mathsprint.domain.learn.LessonCard
import com.ashitakalax.mathsprint.domain.learn.Lessons
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GradePlan
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.display
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.BlankBox
import com.ashitakalax.mathsprint.ui.components.ChoiceChip
import com.ashitakalax.mathsprint.ui.components.ChoiceRow
import com.ashitakalax.mathsprint.ui.components.FlipCard
import com.ashitakalax.mathsprint.ui.components.MathTokens
import com.ashitakalax.mathsprint.ui.components.MinTouch
import com.ashitakalax.mathsprint.ui.components.PromptView
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.VisualView
import com.ashitakalax.mathsprint.ui.game.spokenPrompt
import com.ashitakalax.mathsprint.ui.navigation.LearnRoute
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.topicColor
import com.ashitakalax.mathsprint.ui.topics.difficultyName
import com.ashitakalax.mathsprint.ui.topics.topicName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

data class LearnUiState(
    val difficulty: Difficulty = Difficulty.BEGINNER,
    val deck: List<Flashcard> = emptyList(),
    val index: Int = 0,
    val flipped: Boolean = false,
)

@HiltViewModel
class LearnViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val settings: SettingsRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    val topic: Topic = Topic.valueOf(savedState.toRoute<LearnRoute>().topic)
    val lessons: List<LessonCard> = Lessons.forTopic(topic)

    private val _state = MutableStateFlow(LearnUiState())
    val state: StateFlow<LearnUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = settings.settings.first().activeProfileId?.let { profiles.get(it) }
            setDifficulty(profile?.let { GradePlan.difficulty(it.gradeLevel) } ?: Difficulty.BEGINNER)
        }
    }

    fun setDifficulty(difficulty: Difficulty) {
        viewModelScope.launch {
            val s = settings.settings.first()
            val options = GeneratorOptions(
                allowNegatives = s.allowNegatives,
                divisionRemainders = s.divisionRemainders && difficulty == Difficulty.ADVANCED,
                maxTable = if (s.largeTables) 20 else 12,
            )
            val deck = Flashcards.deck(topic, difficulty, options, Random.Default)
            _state.value = LearnUiState(difficulty, deck)
        }
    }

    fun flip() = _state.update { it.copy(flipped = !it.flipped) }

    fun move(by: Int) = _state.update {
        it.copy(index = (it.index + by).coerceIn(0, (it.deck.size - 1).coerceAtLeast(0)), flipped = false)
    }
}

/** Lessons with pictures for a topic, and a deck of flashcards that flip to show the answer and a trick. */
@Composable
fun LearnScreen(onPractice: (Topic, Difficulty) -> Unit, onBack: () -> Unit, vm: LearnViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var cards by rememberSaveable { mutableStateOf(false) }
    val topic = vm.topic
    ScreenScaffold(stringResource(R.string.learn_title, topicName(topic)), onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            ChoiceRow(
                listOf(false, true),
                cards,
                { stringResource(if (it) R.string.flashcards else R.string.lessons) },
                { cards = it },
                Modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (cards) {
                FlashcardDeck(state, topic, vm, onPractice)
            } else {
                LazyColumn(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(vm.lessons) { LessonView(it, topic) }
                    item {
                        BigButton(stringResource(R.string.practice_this), { onPractice(topic, state.difficulty) }, Modifier.fillMaxWidth(), color = topicColor(topic))
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonView(card: LessonCard, topic: Topic) {
    val feedback = LocalFeedback.current
    val title = UiText(card.title).asString()
    val body = UiText(card.body).asString()
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = topicColor(topic))
                ChoiceChip("🔊", false, { feedback.speak("$title. $body") }, Modifier.size(MinTouch))
            }
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge)
            if (card.example.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.example), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MathTokens(card.example, fontSize = 32.sp)
            }
            card.visual?.let {
                Spacer(Modifier.height(10.dp))
                VisualView(it, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FlashcardDeck(state: LearnUiState, topic: Topic, vm: LearnViewModel, onPractice: (Topic, Difficulty) -> Unit) {
    val feedback = LocalFeedback.current
    val card = state.deck.getOrNull(state.index)
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ChoiceRow(Difficulty.entries, state.difficulty, { difficultyName(it) }, vm::setDifficulty)
        Spacer(Modifier.height(12.dp))
        if (card != null) {
            Text(stringResource(R.string.card_of, state.index + 1, state.deck.size), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            val color = topicColor(topic)
            FlipCard(
                state.flipped,
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 280.dp)
                    .clickable(role = Role.Button) {
                        feedback.tap()
                        vm.flip()
                    },
                front = {
                    CardFace(color.copy(alpha = 0.14f)) {
                        Text(card.question.instruction.asString(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        PromptView(card.question.prompt, fontSize = 40.sp, blank = { BlankBox(40.sp, "?") })
                    }
                },
                back = {
                    CardFace(color.copy(alpha = 0.28f)) {
                        val answer = card.question.answer
                        val shown = if (answer is Answer.Option) {
                            stringResource(if (answer.index == 0) R.string.left_group else R.string.right_group)
                        } else {
                            answer.display()
                        }
                        PromptView(card.question.prompt, fontSize = 40.sp, blank = { BlankBox(40.sp, shown, highlighted = false) })
                        Spacer(Modifier.height(16.dp))
                        Text("💡 " + card.trick.asString(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tap_to_flip), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceChip("🔊", false, { feedback.speak(spokenPrompt(card.question.prompt)) }, Modifier.size(MinTouch))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(stringResource(R.string.previous), { vm.move(-1) }, Modifier.weight(1f), enabled = state.index > 0)
                BigButton(stringResource(R.string.next), { vm.move(1) }, Modifier.weight(1f), enabled = state.index < state.deck.size - 1)
            }
            Spacer(Modifier.height(16.dp))
            BigButton(stringResource(R.string.practice_this), { onPractice(topic, state.difficulty) }, Modifier.fillMaxWidth(), color = color)
        }
    }
}

@Composable
private fun CardFace(tint: androidx.compose.ui.graphics.Color, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().heightIn(min = 280.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tint.compositeOver(MaterialTheme.colorScheme.surface)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 280.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
        }
    }
}
