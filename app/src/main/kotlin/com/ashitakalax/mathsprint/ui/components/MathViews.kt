package com.ashitakalax.mathsprint.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.model.FractionStyle
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import kotlin.math.abs
import kotlin.math.min

/**
 * Draws an equation the way it is written on paper: fractions stacked, exponents raised and
 * square roots with a bar. A blank shows [blank], such as the answer being typed, or a "?" box.
 */
@Composable
fun MathTokens(
    tokens: List<MathToken>,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 40.sp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    blank: (@Composable () -> Unit)? = null,
) {
    val spoken = tokens.joinToString(" ") { spokenToken(it) }
    FlowRow(
        modifier.semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        tokens.forEach { token ->
            when (token) {
                is MathToken.Num -> MathText(token.text, fontSize, color)
                is MathToken.Op -> MathText(token.symbol, fontSize, color.copy(alpha = 0.8f))
                is MathToken.Paren -> MathText(if (token.open) "(" else ")", fontSize, color)
                is MathToken.Symbol -> Text(token.emoji, fontSize = fontSize)
                is MathToken.Frac -> StackedFraction(token.whole, token.numerator, token.denominator, fontSize, color, blank)
                is MathToken.Power -> PowerView(token.base, token.exponent, fontSize, color)
                is MathToken.Root -> RootView(token.radicand, fontSize, color)
                MathToken.Blank -> blank?.invoke() ?: BlankBox(fontSize)
            }
        }
    }
}

private fun spokenToken(token: MathToken): String = when (token) {
    is MathToken.Num -> token.text
    is MathToken.Op -> token.symbol
    is MathToken.Paren -> if (token.open) "(" else ")"
    is MathToken.Symbol -> token.emoji
    is MathToken.Frac -> listOfNotNull(token.whole, "${token.numerator ?: "?"}/${token.denominator ?: "?"}").joinToString(" ")
    is MathToken.Power -> "${token.base}^${token.exponent}"
    is MathToken.Root -> "√${token.radicand}"
    MathToken.Blank -> "?"
}

@Composable
private fun MathText(text: String, fontSize: TextUnit, color: Color) {
    Text(text, fontSize = fontSize, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
}

@Composable
fun BlankBox(fontSize: TextUnit = 40.sp, content: String? = null, highlighted: Boolean = true, modifier: Modifier = Modifier) {
    val game = LocalGameColors.current
    val description = stringResource(R.string.cd_blank)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .sizeIn(minWidth = (fontSize.value * 1.4f).dp, minHeight = (fontSize.value * 1.4f).dp)
            .clip(shape)
            .background(game.blank)
            .border(3.dp, if (highlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = 8.dp)
            .semantics { if (content == null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            content ?: "?",
            fontSize = fontSize * 0.9f,
            fontWeight = FontWeight.Bold,
            color = if (content == null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A fraction written vertically, with an optional whole part in front; null parts are blanks. */
@Composable
fun StackedFraction(
    whole: String?,
    numerator: String?,
    denominator: String?,
    fontSize: TextUnit = 40.sp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    blank: (@Composable () -> Unit)? = null,
) {
    val small = fontSize * 0.72f
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (whole != null) {
            MathText(whole, fontSize, color)
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
            if (numerator != null) MathText(numerator, small, color) else blank?.invoke() ?: BlankBox(small)
            Box(
                Modifier
                    .fillMaxWidth()
                    .widthIn(min = (small.value * 1.2f).dp)
                    .height(3.dp)
                    .background(color, RoundedCornerShape(2.dp)),
            )
            if (denominator != null) MathText(denominator, small, color) else blank?.invoke() ?: BlankBox(small)
        }
    }
}

@Composable
private fun PowerView(base: String, exponent: String, fontSize: TextUnit, color: Color) {
    Row {
        MathText(base, fontSize, color)
        Text(exponent, fontSize = fontSize * 0.55f, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun RootView(radicand: String, fontSize: TextUnit, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MathText("√", fontSize, color)
        Text(
            radicand,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.drawBehind {
                drawLine(color, Offset(0f, 2.dp.toPx()), Offset(size.width, 2.dp.toPx()), strokeWidth = 3.dp.toPx())
            },
        )
    }
}

/** A plain answer string such as `3/4` or `1 1/2`, drawn with stacked fractions. */
@Composable
fun AnswerText(text: String, fontSize: TextUnit = 32.sp, color: Color = MaterialTheme.colorScheme.onSurface) {
    val mixed = Regex("^(−?\\d+) (\\d+)/(\\d+)$").find(text)
    val simple = Regex("^(−?\\d+)/(\\d+)$").find(text)
    when {
        mixed != null -> StackedFraction(mixed.groupValues[1], mixed.groupValues[2], mixed.groupValues[3], fontSize, color)
        simple != null -> StackedFraction(null, simple.groupValues[1], simple.groupValues[2], fontSize, color)
        else -> Text(text, fontSize = fontSize, fontWeight = FontWeight.Bold, color = color)
    }
}

/** The question itself: an equation, objects to count, groups to compare, or a fraction picture. */
@Composable
fun PromptView(prompt: Prompt, modifier: Modifier = Modifier, fontSize: TextUnit = 44.sp, blank: (@Composable () -> Unit)? = null) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when (prompt) {
            is Prompt.Equation -> MathTokens(prompt.tokens, fontSize = fontSize, blank = blank)
            is Prompt.CountObjects -> ObjectGrid(prompt.item.emoji, prompt.count)
            is Prompt.ChangeObjects -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ObjectGrid(prompt.item.emoji, prompt.start)
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (prompt.delta > 0) "+ " else "− ") + prompt.item.emoji.repeat(abs(prompt.delta)),
                    fontSize = 34.sp,
                    textAlign = TextAlign.Center,
                    color = if (prompt.delta > 0) LocalGameColors.current.correct else LocalGameColors.current.wrong,
                )
            }
            is Prompt.CompareGroups -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Panel(Modifier.weight(1f)) { ObjectGrid(prompt.item.emoji, prompt.left, size = 30.sp) }
                Panel(Modifier.weight(1f)) { ObjectGrid(prompt.item.emoji, prompt.right, size = 30.sp) }
            }
            is Prompt.Sequence -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                prompt.terms.forEachIndexed { i, term ->
                    if (term == null) blank?.invoke() ?: BlankBox(fontSize * 0.75f) else MathText(MathFormat.number(term), fontSize * 0.75f, MaterialTheme.colorScheme.onSurface)
                    if (i < prompt.terms.lastIndex) MathText(",", fontSize * 0.75f, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is Prompt.FractionPicture -> FractionPicture(prompt.numerator, prompt.denominator, prompt.style, Modifier.size(180.dp))
        }
    }
}

@Composable
fun ObjectGrid(emoji: String, count: Int, size: TextUnit = 40.sp, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        maxItemsInEachRow = 5,
    ) {
        repeat(count) { Text(emoji, fontSize = size) }
    }
}

/** A circle or bar cut into [denominator] equal parts with [numerator] shaded. */
@Composable
fun FractionPicture(numerator: Int, denominator: Int, style: FractionStyle, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val outline = MaterialTheme.colorScheme.onSurface
    val empty = MaterialTheme.colorScheme.surfaceVariant
    when (style) {
        FractionStyle.PIE -> Canvas(modifier.aspectRatio(1f)) {
            val d = min(size.width, size.height) - 8.dp.toPx()
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            val sweep = 360f / denominator
            repeat(denominator) { i ->
                drawArc(if (i < numerator) color else empty, -90f + i * sweep, sweep, useCenter = true, topLeft = topLeft, size = Size(d, d))
                drawArc(outline, -90f + i * sweep, sweep, useCenter = true, topLeft = topLeft, size = Size(d, d), style = Stroke(3.dp.toPx()))
            }
        }
        FractionStyle.BAR -> FractionBar(Fraction.of(numerator, denominator), modifier.height(64.dp), color)
    }
}

@Composable
fun FractionBar(value: Fraction, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val outline = MaterialTheme.colorScheme.onSurface
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth()) {
        val parts = value.denominator.toInt().coerceIn(1, 60)
        val wholes = maxOf(1, ((value.numerator + value.denominator - 1) / value.denominator).toInt())
        val cellWidth = size.width / (parts * wholes)
        repeat(parts * wholes) { i ->
            val left = i * cellWidth
            drawRect(if (i < value.numerator) color else empty, Offset(left, 0f), Size(cellWidth, size.height))
            drawRect(outline, Offset(left, 0f), Size(cellWidth, size.height), style = Stroke(2.dp.toPx()))
        }
    }
}

/** The picture that goes with a question: dot arrays, equal groups, a number line, fraction bars. */
@Composable
fun VisualView(visual: Visual, modifier: Modifier = Modifier) {
    val dot = MaterialTheme.colorScheme.secondary
    when (visual) {
        is Visual.DotArray -> DotGrid(visual.rows, visual.columns, modifier, dot)
        is Visual.Square -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            DotGrid(visual.side, visual.side, Modifier, dot)
            if (visual.cube) Text("× ${visual.side}", style = MaterialTheme.typography.titleLarge)
        }
        is Visual.EqualGroups -> FlowRow(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(visual.groups) {
                Box(
                    Modifier
                        .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                        .padding(8.dp),
                ) { DotCluster(visual.perGroup, dot) }
            }
            if (visual.leftOver > 0) {
                Box(Modifier.border(2.dp, LocalGameColors.current.warning, RoundedCornerShape(50)).padding(8.dp)) {
                    DotCluster(visual.leftOver, LocalGameColors.current.warning)
                }
            }
        }
        is Visual.NumberLine -> NumberLine(visual, modifier)
        is Visual.FractionBars -> Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            visual.fractions.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(64.dp)) { AnswerText(MathFormat.fraction(f), 20.sp) }
                    FractionBar(f, Modifier.weight(1f).height(36.dp))
                }
            }
        }
        is Visual.Objects -> ObjectGrid(visual.item.emoji, visual.count, 32.sp, modifier)
    }
}

@Composable
private fun DotGrid(rows: Int, columns: Int, modifier: Modifier, color: Color, maxDot: Dp = 22.dp) {
    val r = rows.coerceAtLeast(1)
    val c = columns.coerceAtLeast(1)
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(c.toFloat() / r)
            .sizeIn(maxWidth = maxDot * c * 1.6f, maxHeight = maxDot * r * 1.6f),
    ) {
        val cell = min(size.width / c, size.height / r)
        val radius = cell * 0.36f
        val left = (size.width - cell * c) / 2
        val top = (size.height - cell * r) / 2
        for (y in 0 until r) for (x in 0 until c) {
            drawCircle(color, radius, Offset(left + cell * (x + 0.5f), top + cell * (y + 0.5f)))
        }
    }
}

@Composable
private fun DotCluster(count: Int, color: Color) {
    FlowRow(Modifier.widthIn(max = 88.dp), maxItemsInEachRow = 4, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count) { Box(Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(color)) }
    }
}

@Composable
private fun NumberLine(line: Visual.NumberLine, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val jumpColor = MaterialTheme.colorScheme.primary
    val labelStyle = MaterialTheme.typography.labelMedium
    val span = (line.to - line.from).coerceAtLeast(1)
    val step = when {
        span <= 20 -> 1L
        span <= 50 -> 5L
        else -> 10L
    }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val pad = 12.dp.toPx()
            val y = size.height * 0.7f
            fun xOf(v: Long) = pad + (v - line.from).toFloat() / span * (size.width - 2 * pad)
            drawLine(ink, Offset(pad, y), Offset(size.width - pad, y), strokeWidth = 3.dp.toPx())
            var v = line.from
            while (v <= line.to) {
                drawLine(ink, Offset(xOf(v), y - 8.dp.toPx()), Offset(xOf(v), y + 8.dp.toPx()), strokeWidth = 2.dp.toPx())
                v += step
            }
            val x1 = xOf(line.start)
            val x2 = xOf(line.start + line.jump)
            val top = y - 40.dp.toPx()
            drawArc(
                jumpColor, 180f, 180f, useCenter = false,
                topLeft = Offset(min(x1, x2), top), size = Size(abs(x2 - x1).coerceAtLeast(1f), (y - top) * 2),
                style = Stroke(4.dp.toPx()),
            )
            drawCircle(jumpColor, 7.dp.toPx(), Offset(x1, y))
            drawCircle(jumpColor, 7.dp.toPx(), Offset(x2, y), style = Stroke(3.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(MathFormat.number(line.from), style = labelStyle)
            Text(MathFormat.number(line.start) + " → " + MathFormat.number(line.start + line.jump), style = labelStyle, color = jumpColor)
            Text(MathFormat.number(line.to), style = labelStyle)
        }
    }
}
