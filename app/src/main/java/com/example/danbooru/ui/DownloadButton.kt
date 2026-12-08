package com.example.danbooru.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Track: Color get() = PinRed.copy(alpha = 0.16f)

private enum class Phase { Idle, Loading, Saved }

/**
 * Download pill that fills up with the download. [progress] is null when nothing is downloading,
 * -1 while the size is unknown, else 0..1.
 */
@Composable
fun DownloadButton(saved: Boolean, progress: Float?, queued: Boolean = false, onClick: () -> Unit) {
    val fill = remember { Animatable(0f) }
    // stays true a moment after a download ends, so even a very fast one is seen filling up
    var filling by remember { mutableStateOf(progress != null) }
    if (progress != null && !filling) filling = true

    LaunchedEffect(progress, saved) {
        if (progress != null) {
            if (progress >= 0f) fill.animateTo(progress, tween(300, easing = FastOutSlowInEasing))
        } else if (filling) {
            if (saved) {
                fill.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
                delay(300)
            }
            filling = false
            fill.snapTo(0f)
        }
    }

    val phase = when {
        filling -> Phase.Loading
        saved -> Phase.Saved
        else -> Phase.Idle
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.94f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "press",
    )
    val background by animateColorAsState(
        when (phase) { Phase.Idle -> PinRed; Phase.Loading -> Track; Phase.Saved -> PinGray }, label = "background",
    )

    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .animateContentSize()
            .height(42.dp)
            .widthIn(min = if (phase == Phase.Loading) 148.dp else 124.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(background)
            .clickable(
                interactionSource = interaction, indication = null,
                enabled = phase != Phase.Loading, onClick = onClick,
            ),
        Alignment.Center,
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.7f)) togetherWith fadeOut(tween(120)) },
            contentAlignment = Alignment.Center,
            label = "phase",
        ) { shown ->
            when (shown) {
                Phase.Idle -> Label("Download", OnAccent)
                Phase.Saved -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides TextColor) {
                        Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                    }
                    Label("Saved", TextColor)
                }
                Phase.Loading -> Box(Modifier.size(width = 148.dp, height = 42.dp)) {
                    Filling(fraction = fill.value, unknownSize = progress != null && progress < 0f, queued = queued)
                }
            }
        }
    }
}

@Composable
private fun Filling(fraction: Float, unknownSize: Boolean, queued: Boolean) {
    val shine by rememberInfiniteTransition(label = "shine").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "shine",
    )
    val text = if (queued) "Queued" else if (unknownSize) "Loading…" else "${(fraction * 100).toInt().coerceIn(0, 100)}%"

    // red text on the pale track
    Box(Modifier.size(width = 148.dp, height = 42.dp), Alignment.Center) { Label(text, PinRed) }

    // the same label in white on red, cut off at the current progress
    Box(
        Modifier.size(width = 148.dp, height = 42.dp)
            .drawWithContent {
                val scope = this
                if (!unknownSize) clipRect(right = size.width * fraction) { scope.drawContent() }
            }
            .background(PinRed)
            .drawBehind { sweep(shine, Color.White.copy(alpha = 0.35f)) },
        Alignment.Center,
    ) { Label(text, OnAccent) }

    // size not known yet: only a light band moving across the track
    if (unknownSize) {
        Box(Modifier.size(width = 148.dp, height = 42.dp).drawBehind { sweep(shine, PinRed.copy(alpha = 0.25f)) })
    }
}

/** A soft band of [color]; [at] 0..1 moves it from just left of the area to just right of it. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.sweep(at: Float, color: Color) {
    val band = size.width * 0.45f
    val x = -band + (size.width + band) * at
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, color, Color.Transparent), startX = x, endX = x + band),
        topLeft = Offset(x, 0f),
        size = androidx.compose.ui.geometry.Size(band, size.height),
    )
}

@Composable
private fun Label(text: String, color: Color) {
    Text(text, Modifier.padding(horizontal = 20.dp), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}
