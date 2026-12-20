package com.ashitakalax.mathsprint.ui.solver

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.solver.MathSolver
import com.ashitakalax.mathsprint.domain.solver.SolveResult
import com.ashitakalax.mathsprint.domain.solver.SolutionStep
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ChoiceChip
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.KeyButton
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class SolverUiState(
    val input: String = "",
    val result: SolveResult? = null,
    val open: Set<Int> = emptySet(),
)

@HiltViewModel
class SolverViewModel @Inject constructor() : ViewModel() {
    private val _state = MutableStateFlow(SolverUiState())
    val state: StateFlow<SolverUiState> = _state.asStateFlow()

    fun type(text: String) = _state.update { if (it.input.length >= MAX_LENGTH) it else it.copy(input = it.input + text, result = null) }

    fun delete() = _state.update { it.copy(input = it.input.dropLast(1), result = null) }

    fun clear() {
        _state.value = SolverUiState()
    }

    fun example(text: String) {
        _state.value = SolverUiState(input = text)
        solve()
    }

    /** Solves the problem offline and opens the first step. */
    fun solve() = _state.update { s ->
        if (s.input.isBlank()) return@update s
        val result = MathSolver.solve(s.input)
        s.copy(result = result, open = if (result is SolveResult.Success) setOf(0) else emptySet())
    }

    fun toggle(step: Int) = _state.update { it.copy(open = if (step in it.open) it.open - step else it.open + step) }

    fun setAll(open: Boolean) = _state.update { s ->
        val steps = (s.result as? SolveResult.Success)?.solution?.steps?.size ?: 0
        s.copy(open = if (open) (0 until steps).toSet() else emptySet())
    }

    companion object {
        const val MAX_LENGTH = 60

        /** The examples a learner can try, one for each kind of working the helper explains. */
        val EXAMPLES = listOf(
            "47 + 38",
            "62 ${Symbols.MINUS} 28",
            "23 ${Symbols.TIMES} 14",
            "156 ${Symbols.DIVIDE} 12",
            "3 + 4 ${Symbols.TIMES} (6 ${Symbols.MINUS} 2)²",
            "1/3 + 1/4",
            "2x + 5 = 13",
        )
    }
}

/** The homework helper: type a problem on the keypad and get the answer with every step. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SolverScreen(onBack: () -> Unit, vm: SolverViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val feedback = LocalFeedback.current
    ScreenScaffold(stringResource(R.string.solver_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (s.input.isEmpty()) {
                    Text(stringResource(R.string.solver_hint), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(s.input + "▏", Modifier.horizontalScroll(rememberScrollState()), fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Spacer(Modifier.height(12.dp))
            SolverKeypad(
                onType = {
                    feedback.tap()
                    vm.type(it)
                },
                onDelete = {
                    feedback.tap()
                    vm.delete()
                },
                onClear = vm::clear,
            )
            Spacer(Modifier.height(12.dp))
            BigButton(stringResource(R.string.solver_solve), vm::solve, Modifier.fillMaxWidth(), enabled = s.input.isNotBlank(), leading = "🧠")

            when (val result = s.result) {
                is SolveResult.Failure -> {
                    Spacer(Modifier.height(12.dp))
                    Panel(Modifier.fillMaxWidth()) {
                        Text("🤔 " + result.reason.asString(), style = MaterialTheme.typography.bodyLarge, color = LocalGameColors.current.wrong)
                    }
                }
                is SolveResult.Success -> {
                    val solution = result.solution
                    Spacer(Modifier.height(12.dp))
                    Panel(Modifier.fillMaxWidth()) {
                        Text(solution.problem, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.solver_answer), style = MaterialTheme.typography.labelLarge)
                        Text(solution.answer.asString(), fontSize = 34.sp, fontWeight = FontWeight.Black, color = LocalGameColors.current.correct)
                        if (solution.approximate) Text(stringResource(R.string.solver_approximate), style = MaterialTheme.typography.bodySmall)
                    }
                    if (solution.steps.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle(stringResource(R.string.solver_steps), Modifier.weight(1f))
                            val allOpen = s.open.size == solution.steps.size
                            Text(
                                stringResource(if (allOpen) R.string.solver_hide_all else R.string.solver_show_all),
                                Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { vm.setAll(!allOpen) }.padding(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        solution.steps.forEachIndexed { i, step ->
                            StepView(i, step, i in s.open) { vm.toggle(i) }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
                null -> {
                    SectionTitle(stringResource(R.string.solver_try))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SolverViewModel.EXAMPLES.forEach { example ->
                            ChoiceChip(example, false, { vm.example(example) })
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SolverKeypad(onType: (String) -> Unit, onDelete: () -> Unit, onClear: () -> Unit) {
    val keys = listOf(
        listOf("7", "8", "9", Symbols.DIVIDE, "⌫"),
        listOf("4", "5", "6", Symbols.TIMES, "("),
        listOf("1", "2", "3", Symbols.MINUS, ")"),
        listOf("0", ".", "/", Symbols.PLUS, "^"),
        listOf("x", Symbols.EQUALS, Symbols.ROOT, "²", "C"),
    )
    val deleteLabel = stringResource(R.string.keypad_delete)
    val clearLabel = stringResource(R.string.solver_clear)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val digit = key.first().isDigit() || key == "."
                    when (key) {
                        "⌫" -> KeyButton(key, onDelete, Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer, contentDescription = deleteLabel)
                        "C" -> KeyButton(key, onClear, Modifier.weight(1f), color = MaterialTheme.colorScheme.errorContainer, contentDescription = clearLabel)
                        else -> KeyButton(
                            key,
                            {
                                // Operators get spaces around them so the problem reads the way it is written.
                                val spaced = key in listOf(Symbols.PLUS, Symbols.MINUS, Symbols.TIMES, Symbols.DIVIDE, Symbols.EQUALS)
                                onType(if (spaced) " $key " else key)
                            },
                            Modifier.weight(1f),
                            color = if (digit) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepView(index: Int, step: SolutionStep, open: Boolean, onToggle: () -> Unit) {
    val title = step.title.asString()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = title }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text("${index + 1}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (open) "▲" else "▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp, start = 48.dp)) {
                Text(step.detail.asString(), style = MaterialTheme.typography.bodyLarge)
                step.expression?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, fontSize = 22.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
