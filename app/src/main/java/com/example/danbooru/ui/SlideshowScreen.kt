package com.example.danbooru.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.example.danbooru.AppSettings
import com.example.danbooru.Library
import com.example.danbooru.Post
import com.example.danbooru.detailUrl

/** Fullscreen slideshow through [list], starting at [start]. Tap pauses/plays, swipe changes image. */
@Composable
fun SlideshowScreen(list: List<Post>, start: Int, more: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var index by remember { mutableIntStateOf(start.coerceAtLeast(0)) }
    var playing by remember { mutableStateOf(true) }
    var drag by remember { mutableFloatStateOf(0f) }
    val progress = remember { Animatable(0f) }
    val post = list.getOrNull(index)

    BackHandler(onBack = onClose)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    fun step(d: Int): Boolean {
        val n = index + d
        if (n in list.indices) { index = n; return true }
        if (d > 0 && AppSettings.slideLoop && list.isNotEmpty()) { index = 0; return true }
        return false
    }

    LaunchedEffect(index, playing) {
        if (index >= list.size - 4) more()
        // warm up the next image so the switch is instant
        list.getOrNull(index + 1)?.let {
            ctx.imageLoader.enqueue(ImageRequest.Builder(ctx).data(Library.file(it.id) ?: it.detailUrl).size(2400).build())
        }
        progress.snapTo(0f)
        if (playing) {
            progress.animateTo(1f, tween(AppSettings.slideSeconds * 1000, easing = LinearEasing))
            if (!step(1)) playing = false
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onTap = { playing = !playing }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (drag < -100f) step(1) else if (drag > 100f) step(-1)
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                    onHorizontalDrag = { change, amount -> change.consume(); drag += amount },
                )
            },
    ) {
        if (post != null) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(Library.file(post.id) ?: post.detailUrl).size(2400).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        LinearProgressIndicator(
            progress = { progress.value },
            modifier = Modifier.fillMaxWidth().statusBarsPadding(),
            color = PinRed,
            trackColor = Color.Transparent,
        )
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close", tint = Color.White) }
            Box(Modifier.weight(1f))
            Text("${index + 1} / ${list.size}", Modifier.padding(end = 16.dp), color = Color.White)
        }
        if (!playing) {
            Box(
                Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape).background(Color(0x99000000))
                    .clickable { playing = true },
                Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, "Play", Modifier.size(44.dp), tint = Color.White) }
        }
    }
}
