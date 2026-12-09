package com.rs118.danbooru.ui

import androidx.media3.common.Player
import com.rs118.danbooru.isVideo
import kotlinx.coroutines.delay
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import com.rs118.danbooru.detailUrl

/** Fullscreen slideshow through [list], starting at [start]. Tap pauses/plays, swipe changes. Videos play to the end. */
@Composable
fun SlideshowScreen(list: List<Post>, start: Int, more: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var index by remember { mutableIntStateOf(start.coerceAtLeast(0)) }
    var playing by remember { mutableStateOf(true) }
    var drag by remember { mutableFloatStateOf(0f) }
    val progress = remember { Animatable(0f) }
    val post = list.getOrNull(index)
    val player = if (post?.isVideo == true) rememberVideoPlayer(post, slideshow = true) else null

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

    LaunchedEffect(index, playing, post?.id) {
        if (index >= list.size - 4) more()
        // warm up the next image so the switch is instant
        list.getOrNull(index + 1)?.let {
            ctx.imageLoader.enqueue(ImageRequest.Builder(ctx).data(Library.picture(it, it.detailUrl)).size(2400).build())
        }
        if (player == null) {
            progress.snapTo(0f)
            if (playing) {
                progress.animateTo(1f, tween(AppSettings.slideSeconds * 1000, easing = LinearEasing))
                if (!step(1)) playing = false
            }
            return@LaunchedEffect
        }
        // a video sets its own pace: move on when it ends
        if (!playing) { player.pause(); return@LaunchedEffect }
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
        while (true) {
            delay(200)
            // paused from outside: headphones disconnected, or the app was left
            if (!player.playWhenReady) { playing = false; break }
            val length = player.duration
            if (length > 0) progress.snapTo((player.currentPosition.toFloat() / length).coerceIn(0f, 1f))
            val failed = player.playerError != null
            if (!failed && player.playbackState != Player.STATE_ENDED) continue
            if (failed) delay(AppSettings.slideSeconds * 1000L)
            val before = index
            if (!step(1)) { playing = false; break }
            if (index != before) break          // the next one starts its own run
            player.seekTo(0)                    // a single video looping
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
        if (post != null && player != null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { VideoSurface(player, post) }
        } else if (post != null) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(Library.picture(post, post.detailUrl)).size(2400).crossfade(true).build(),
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
            if (player != null) {
                IconButton(onClick = {
                    Playback.muted = !Playback.muted
                    player.volume = if (Playback.muted) 0f else 1f
                }) {
                    Icon(
                        if (Playback.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        if (Playback.muted) "Unmute" else "Mute", tint = Color.White,
                    )
                }
            }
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
