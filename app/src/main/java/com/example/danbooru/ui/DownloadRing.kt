package com.example.danbooru.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.danbooru.Downloads

/**
 * While post [id] is downloading, draws its progress as a line around the image's rounded edge,
 * clockwise from the top middle. Put it before the clip in the modifier chain.
 */
@Composable
fun Modifier.downloadRing(id: Long, radius: Dp): Modifier {
    val task = Downloads.task(id) ?: return this
    val fraction = task.fraction
    val animated = animateFloatAsState(fraction.coerceAtLeast(0f), tween(250), label = "ring")
    // size not known: a short piece runs around instead
    val spin: State<Float>? = if (task.running && fraction < 0f) {
        rememberInfiniteTransition(label = "ring").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "spin",
        )
    } else null
    val full = remember { Path() }
    val part = remember { Path() }
    val measure = remember { PathMeasure() }

    return drawWithContent {
        drawContent()
        val width = 4.dp.toPx()
        full.roundedFromTop(size, radius.toPx(), width / 2)
        // faint track, which is all a queued download shows
        drawPath(full, Color.Black.copy(alpha = 0.25f), style = Stroke(width))
        measure.setPath(full, false)
        val length = measure.length
        part.reset()
        if (spin != null) {
            val from = spin.value * length
            val to = from + length * 0.2f
            measure.getSegment(from, minOf(to, length), part, true)
            if (to > length) measure.getSegment(0f, to - length, part, true)
        } else if (animated.value > 0f) {
            measure.getSegment(0f, length * animated.value, part, true)
        }
        drawPath(part, PinRed, style = Stroke(width, cap = StrokeCap.Round))
    }
}

/** A rounded rectangle that starts at the top middle, inset so the whole stroke stays inside. */
private fun Path.roundedFromTop(size: Size, radius: Float, inset: Float) {
    reset()
    val l = inset
    val t = inset
    val r = size.width - inset
    val b = size.height - inset
    val c = (radius - inset).coerceIn(0f, minOf(r - l, b - t) / 2)
    val d = c * 2
    moveTo(size.width / 2, t)
    lineTo(r - c, t)
    arcTo(Rect(r - d, t, r, t + d), -90f, 90f, false)
    lineTo(r, b - c)
    arcTo(Rect(r - d, b - d, r, b), 0f, 90f, false)
    lineTo(l + c, b)
    arcTo(Rect(l, b - d, l + d, b), 90f, 90f, false)
    lineTo(l, t + c)
    arcTo(Rect(l, t, l + d, t + d), 180f, 90f, false)
    close()
}
