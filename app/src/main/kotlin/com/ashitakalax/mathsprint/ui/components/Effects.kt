package com.ashitakalax.mathsprint.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import kotlin.math.sin
import kotlin.random.Random

/** The colour of a timer with [fraction] of its time left: green, then amber, then red. */
@Composable
fun timerColor(fraction: Float): Color {
    val c = LocalGameColors.current
    return if (fraction > 0.5f) lerp(c.warning, c.correct, (fraction - 0.5f) * 2f) else lerp(c.wrong, c.warning, fraction * 2f)
}

/** A bar that empties smoothly as time runs out. The colour changes gradually; nothing flashes. */
@Composable
fun TimerBar(fraction: Float, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(f)
                .clip(RoundedCornerShape(6.dp))
                .background(timerColor(f)),
        )
    }
}

/** Shakes sideways each time [trigger] changes: a gentle "not quite". */
fun Modifier.shake(trigger: Int): Modifier = composed {
    val offset = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) offset.animateTo(x, tween(45))
    }
    val density = LocalDensity.current
    graphicsLayer { translationX = with(density) { offset.value.dp.toPx() } }
}

/** Grows in with a little bounce when [key] changes. */
fun Modifier.popIn(key: Any?): Modifier = composed {
    val scale = remember(key) { Animatable(0.6f) }
    LaunchedEffect(key) { scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** A card that turns over: [front] when not [flipped], [back] when it is. */
@Composable
fun FlipCard(flipped: Boolean, modifier: Modifier = Modifier, front: @Composable () -> Unit, back: @Composable () -> Unit) {
    val rotation by animateFloatAsState(if (flipped) 180f else 0f, tween(450), label = "flip")
    Box(
        modifier.graphicsLayer {
            rotationY = rotation
            cameraDistance = 12f * density
        },
    ) {
        if (rotation <= 90f) {
            front()
        } else {
            Box(Modifier.graphicsLayer { rotationY = 180f }) { back() }
        }
    }
}

private class Piece(val x: Float, val speed: Float, val drift: Float, val size: Float, val color: Color, val spin: Float, val phase: Float)

/** Falling confetti for a win. It stops by itself after a few seconds. */
@Composable
fun Confetti(modifier: Modifier = Modifier, seed: Int = 0, durationMs: Long = 3_500) {
    val colors = listOf(Color(0xFFFF5A5F), Color(0xFFFFC21A), Color(0xFF22A45D), Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFFF7AC6))
    val pieces = remember(seed) {
        val r = Random(seed)
        List(90) { Piece(r.nextFloat(), 0.25f + r.nextFloat() * 0.35f, r.nextFloat() * 0.06f, 6f + r.nextFloat() * 8f, colors[r.nextInt(colors.size)], r.nextFloat() * 720f, r.nextFloat() * 6.28f) }
    }
    var elapsed by remember(seed) { mutableLongStateOf(0L) }
    LaunchedEffect(seed) {
        val start = withFrameNanos { it }
        while (elapsed < durationMs) {
            withFrameNanos { now -> elapsed = (now - start) / 1_000_000 }
        }
    }
    if (elapsed >= durationMs) return
    Canvas(modifier.fillMaxSize()) {
        val t = elapsed / 1000f
        pieces.forEach { p ->
            val y = (-0.1f + p.speed * t) * size.height
            val x = (p.x + p.drift * sin(t * 3f + p.phase)) * size.width
            val s = p.size * density
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(p.color, Offset(x - s / 2, y - s / 4), Size(s, s / 2), alpha = (1f - elapsed.toFloat() / durationMs).coerceIn(0f, 1f) * 0.9f + 0.1f)
            }
        }
    }
}
