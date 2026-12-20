package com.ashitakalax.mathsprint.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.generator.AnswerInput
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors

enum class InputBox { WHOLE, NUMERATOR, DENOMINATOR, REMAINDER }

sealed interface Key {
    data class Digit(val digit: Int) : Key
    data object Dot : Key
    data object Minus : Key
    data object FractionBar : Key
    data object Remainder : Key
    data object NextBox : Key
    data object Delete : Key
}

/** What has been typed for one question and which box the next key goes into. */
@Immutable
data class Entry(val input: AnswerInput = AnswerInput(), val focus: InputBox = InputBox.WHOLE) {

    fun text(box: InputBox): String = when (box) {
        InputBox.WHOLE -> input.whole
        InputBox.NUMERATOR -> input.numerator
        InputBox.DENOMINATOR -> input.denominator
        InputBox.REMAINDER -> input.remainder
    }

    private fun with(box: InputBox, value: String): Entry = copy(
        input = when (box) {
            InputBox.WHOLE -> input.copy(whole = value)
            InputBox.NUMERATOR -> input.copy(numerator = value)
            InputBox.DENOMINATOR -> input.copy(denominator = value)
            InputBox.REMAINDER -> input.copy(remainder = value)
        },
    )

    /** The result of pressing [key] for an answer of [kind]. Pure, so it is easy to test. */
    fun press(key: Key, kind: InputKind): Entry {
        val boxes = boxes(kind)
        val current = text(focus)
        return when (key) {
            is Key.Digit -> if (current.length >= MAX_DIGITS) this else with(focus, if (current == "0") "${key.digit}" else current + key.digit)
            Key.Dot -> if (kind != InputKind.DECIMAL && kind != InputKind.WHOLE || focus != InputBox.WHOLE || '.' in current) this
            else with(focus, if (current.isEmpty()) "0." else "$current.")
            Key.Minus -> copy(input = input.copy(negative = !input.negative))
            Key.FractionBar -> when {
                InputBox.NUMERATOR !in boxes -> this
                focus == InputBox.WHOLE -> copy(focus = InputBox.NUMERATOR)
                else -> copy(focus = InputBox.DENOMINATOR)
            }
            Key.Remainder -> if (InputBox.REMAINDER in boxes) copy(focus = InputBox.REMAINDER) else this
            Key.NextBox -> copy(focus = boxes[(boxes.indexOf(focus) + 1) % boxes.size])
            Key.Delete -> when {
                current.isNotEmpty() -> with(focus, current.dropLast(1))
                boxes.indexOf(focus) > 0 -> copy(focus = boxes[boxes.indexOf(focus) - 1])
                input.negative -> copy(input = input.copy(negative = false))
                else -> this
            }
        }
    }

    companion object {
        const val MAX_DIGITS = 7

        fun start(kind: InputKind) = Entry(focus = if (kind == InputKind.FRACTION) InputBox.NUMERATOR else InputBox.WHOLE)

        fun boxes(kind: InputKind): List<InputBox> = when (kind) {
            InputKind.FRACTION -> listOf(InputBox.NUMERATOR, InputBox.DENOMINATOR)
            InputKind.MIXED -> listOf(InputBox.WHOLE, InputBox.NUMERATOR, InputBox.DENOMINATOR)
            InputKind.REMAINDER -> listOf(InputBox.WHOLE, InputBox.REMAINDER)
            else -> listOf(InputBox.WHOLE)
        }
    }
}

/** The boxes the answer is typed into, laid out as it is written: `3 R 2`, or a stacked fraction. */
@Composable
fun AnswerBoxes(kind: InputKind, entry: Entry, onFocus: (InputBox) -> Unit, modifier: Modifier = Modifier, fontSize: TextUnit = 34.sp) {
    val sign = if (entry.input.negative) Symbols.MINUS else ""
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        when (kind) {
            InputKind.FRACTION, InputKind.MIXED -> {
                if (sign.isNotEmpty()) Text(sign, fontSize = fontSize, fontWeight = FontWeight.Bold)
                if (kind == InputKind.MIXED) {
                    InputCell(entry, InputBox.WHOLE, onFocus, fontSize, stringResource(R.string.box_whole))
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
                    InputCell(entry, InputBox.NUMERATOR, onFocus, fontSize * 0.8f, stringResource(R.string.box_top))
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(4.dp).background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp)))
                    InputCell(entry, InputBox.DENOMINATOR, onFocus, fontSize * 0.8f, stringResource(R.string.box_bottom))
                }
            }
            InputKind.REMAINDER -> {
                InputCell(entry, InputBox.WHOLE, onFocus, fontSize, stringResource(R.string.your_answer), prefix = sign)
                Text(" R ", fontSize = fontSize, fontWeight = FontWeight.Bold)
                InputCell(entry, InputBox.REMAINDER, onFocus, fontSize, stringResource(R.string.box_remainder))
            }
            else -> InputCell(entry, InputBox.WHOLE, onFocus, fontSize, stringResource(R.string.your_answer), prefix = sign)
        }
    }
}

@Composable
private fun InputCell(entry: Entry, box: InputBox, onFocus: (InputBox) -> Unit, fontSize: TextUnit, label: String, prefix: String = "") {
    val focused = entry.focus == box
    val text = entry.text(box)
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .sizeIn(minWidth = 72.dp, minHeight = 56.dp)
            .clip(shape)
            .background(if (focused) LocalGameColors.current.blank else MaterialTheme.colorScheme.surface)
            .border(if (focused) 3.dp else 1.dp, if (focused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline, shape)
            .clickable(role = Role.Button) { onFocus(box) }
            .semantics { contentDescription = "$label: ${prefix + text}" }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text((prefix + text).ifEmpty { " " }, fontSize = fontSize, fontWeight = FontWeight.Bold)
    }
}

/**
 * The number pad: digits, delete, a minus toggle, and the key that fits the answer: a fraction
 * bar, "R" for a remainder, or a decimal point. [onSubmit] is the big Check key.
 */
@Composable
fun Keypad(kind: InputKind, onKey: (Key) -> Unit, onSubmit: () -> Unit, submitEnabled: Boolean, modifier: Modifier = Modifier, showMinus: Boolean = true) {
    val feedback = LocalFeedback.current
    val press: (Key) -> Unit = { feedback.tap(); onKey(it) }
    val special: Pair<String, Key>? = when (kind) {
        InputKind.FRACTION, InputKind.MIXED -> "⁄" to Key.FractionBar
        InputKind.REMAINDER -> "R" to Key.Remainder
        InputKind.DECIMAL, InputKind.WHOLE -> "." to Key.Dot
        InputKind.OPTION -> null
    }
    val specialDescription = when (special?.second) {
        Key.FractionBar -> stringResource(R.string.keypad_fraction)
        Key.Remainder -> stringResource(R.string.keypad_remainder)
        else -> special?.first
    }
    val gap = 8.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        val rows = listOf(listOf(7, 8, 9), listOf(4, 5, 6), listOf(1, 2, 3))
        rows.forEachIndexed { r, digits ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                digits.forEach { d -> KeyButton("$d", { press(Key.Digit(d)) }, Modifier.weight(1f)) }
                when (r) {
                    0 -> KeyButton("⌫", { press(Key.Delete) }, Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer, contentDescription = stringResource(R.string.keypad_delete))
                    1 -> KeyButton(
                        "±", { press(Key.Minus) }, Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer,
                        enabled = showMinus, contentDescription = stringResource(R.string.keypad_minus),
                    )
                    else -> KeyButton(
                        special?.first ?: "", { special?.let { press(it.second) } }, Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.secondaryContainer, enabled = special != null, contentDescription = specialDescription,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            KeyButton("0", { press(Key.Digit(0)) }, Modifier.weight(1f))
            if (Entry.boxes(kind).size > 1) {
                KeyButton("⇥", { press(Key.NextBox) }, Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer, contentDescription = stringResource(R.string.keypad_next_box))
            }
            Box(
                Modifier
                    .weight(2f)
                    .heightIn(min = MinTouch)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (submitEnabled) LocalGameColors.current.correct else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = submitEnabled, role = Role.Button, onClick = onSubmit),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.submit), style = MaterialTheme.typography.titleLarge, color = if (submitEnabled) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
