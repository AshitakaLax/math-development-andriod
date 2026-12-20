package com.ashitakalax.mathsprint.ui.tables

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.learn.Flashcards
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.ui.LocalAppSettings
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ChoiceChip
import com.ashitakalax.mathsprint.ui.components.ChoiceRow
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.MinTouch
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.components.VisualView
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.topicColor

/**
 * The times and division tables. Tapping a square highlights its row and column, shows the
 * fact as a dot array and reads it aloud. From here a learner can study one table.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TablesScreen(onStudy: (topic: Topic, table: Int, ordered: Boolean) -> Unit, onBack: () -> Unit) {
    val settings = LocalAppSettings.current
    val feedback = LocalFeedback.current
    var divide by rememberSaveable { mutableStateOf(false) }
    var size by rememberSaveable { mutableIntStateOf(if (settings.largeTables) 20 else 12) }
    var row by rememberSaveable { mutableIntStateOf(7) }
    var column by rememberSaveable { mutableIntStateOf(8) }
    var ordered by rememberSaveable { mutableStateOf(true) }
    val topic = if (divide) Topic.DIVISION else Topic.MULTIPLICATION
    val color = topicColor(topic)

    fun factText(a: Int, b: Int) = if (divide) "${a * b} ${Symbols.DIVIDE} $a ${Symbols.EQUALS} $b" else "$a ${Symbols.TIMES} $b ${Symbols.EQUALS} ${a * b}"

    fun select(a: Int, b: Int) {
        row = a
        column = b
        feedback.tap()
        feedback.speak(factText(a, b))
    }

    ScreenScaffold(stringResource(R.string.tables_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            ChoiceRow(listOf(false, true), divide, { stringResource(if (it) R.string.tables_divide else R.string.tables_multiply) }, { divide = it })
            Spacer(Modifier.height(8.dp))
            ChoiceRow(listOf(12, 20), size, { stringResource(if (it == 12) R.string.tables_size_12 else R.string.tables_size_20) }, {
                size = it
                row = row.coerceAtMost(it)
                column = column.coerceAtMost(it)
            })

            Spacer(Modifier.height(12.dp))
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(factText(row, column), Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    ChoiceChip("🔊", false, { feedback.speak(factText(row, column)) }, Modifier.size(MinTouch))
                }
                Flashcards.tableTrick(row, column)?.let { trick ->
                    Text("💡 " + trick.asString(), style = MaterialTheme.typography.bodyLarge)
                }
                if (row * column <= 144) {
                    Spacer(Modifier.height(8.dp))
                    VisualView(Visual.DotArray(row, column), Modifier.fillMaxWidth())
                }
            }

            if (divide) {
                SectionTitle(stringResource(R.string.tables_pick_divisor))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..size).forEach { n -> ChoiceChip("$n", n == row, { select(n, column) }, Modifier.size(MinTouch), color) }
                }
                Spacer(Modifier.height(12.dp))
                DivisionTable(row, size, column, color) { b -> select(row, b) }
            } else {
                Text(
                    stringResource(R.string.tables_tap_cell),
                    Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TimesGrid(size, row, column, color, ::select)
            }

            SectionTitle(stringResource(R.string.tables_study, row))
            ChoiceRow(
                listOf(true, false),
                ordered,
                { stringResource(if (it) R.string.study_in_order else R.string.study_shuffled) },
                { ordered = it },
            )
            Spacer(Modifier.height(12.dp))
            BigButton(stringResource(R.string.tables_study, row), { onStudy(topic, row, ordered) }, Modifier.fillMaxWidth(), color = color, leading = topic.emoji)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TimesGrid(size: Int, row: Int, column: Int, color: Color, onSelect: (Int, Int) -> Unit) {
    val cell = MinTouch
    val headerColor = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(16.dp))) {
        Row {
            GridCell("×", cell, headerColor, bold = true)
            (1..size).forEach { b -> GridCell("$b", cell, if (b == column) color else headerColor, bold = true) { onSelect(row, b) } }
        }
        (1..size).forEach { a ->
            Row {
                GridCell("$a", cell, if (a == row) color else headerColor, bold = true) { onSelect(a, column) }
                (1..size).forEach { b ->
                    val background = when {
                        a == row && b == column -> color
                        a == row || b == column -> color.copy(alpha = 0.28f)
                        a == b -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val description = stringResource(R.string.cd_cell, a, b, "${a * b}")
                    GridCell("${a * b}", cell, background, bold = a == row && b == column, description = description) { onSelect(a, b) }
                }
            }
        }
    }
}

@Composable
private fun GridCell(
    text: String,
    size: androidx.compose.ui.unit.Dp,
    background: Color,
    bold: Boolean = false,
    description: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val textColor = com.ashitakalax.mathsprint.ui.components.contentColorFor(background).let {
        if (background.alpha < 0.5f) MaterialTheme.colorScheme.onSurface else it
    }
    Box(
        Modifier
            .size(size)
            .background(background)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = if (text.length > 3) 15.sp else 18.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, color = textColor)
    }
}

@Composable
private fun DivisionTable(divisor: Int, size: Int, selected: Int, color: Color, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..size).forEach { b ->
            val chosen = b == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (chosen) color else MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { onSelect(b) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val textColor = if (chosen) com.ashitakalax.mathsprint.ui.components.contentColorFor(color) else MaterialTheme.colorScheme.onSurface
                Text("${divisor * b} ${Symbols.DIVIDE} $divisor", Modifier.width(140.dp), fontSize = 24.sp, color = textColor)
                Text("${Symbols.EQUALS}  $b", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = textColor)
                Text("$divisor ${Symbols.TIMES} $b", fontSize = 16.sp, color = textColor.copy(alpha = 0.7f))
            }
        }
    }
}
