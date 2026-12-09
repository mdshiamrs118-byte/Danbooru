package com.rs118.danbooru.ui

import androidx.compose.runtime.key
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import com.rs118.danbooru.VideoCache
import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import com.rs118.danbooru.formatTime
import com.rs118.danbooru.videoUrl
import kotlinx.coroutines.delay
import java.io.File

/** Choices that carry over from one video to the next, and where each video was left. */
object Playback {
    var speed by mutableFloatStateOf(1f)
    var muted by mutableStateOf(false)
    var loop by mutableStateOf(true)
    /** True while something (the slideshow) covers the player. */
    var covered by mutableStateOf(false)
    val positions = HashMap<Long, Long>()
}

/**
 * A player for [post] that starts playing at once. Released when the page goes away.
 * In the [slideshow] it plays once from the start, and where you left the video is not touched.
 */
@Composable
fun rememberVideoPlayer(post: Post, slideshow: Boolean = false): ExoPlayer {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val player = remember(post.id) {
        val http = DefaultHttpDataSource.Factory().setUserAgent("Danbooru/0.1 (Android)")
                // the saved copy (app file or gallery) when there is one, else stream it
        val uri = when (val local = Library.local(post.id)) {
            is File -> Uri.fromFile(local)
            is Uri -> local
            else -> Uri.parse(post.videoUrl.orEmpty())
        }
        val direct = DefaultDataSource.Factory(ctx, http)
        // only streamed videos go through the cache; saved ones are already on the phone
        val data: DataSource.Factory = if (uri.scheme?.startsWith("http") == true) {
            CacheDataSource.Factory().setCache(VideoCache.get(ctx)).setUpstreamDataSourceFactory(direct)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else direct
        val source = DefaultMediaSourceFactory(data)
        // other audio keeps playing alongside; unplugging or disconnecting headphones pauses the video
        ExoPlayer.Builder(ctx).setMediaSourceFactory(source).setHandleAudioBecomingNoisy(true).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = if (Playback.loop && !slideshow) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (Playback.muted) 0f else 1f
            setPlaybackSpeed(Playback.speed)
            seekTo(if (slideshow) 0L else Playback.positions[post.id] ?: 0L)
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) player.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (!slideshow) {
                val end = player.playbackState == Player.STATE_ENDED
                Playback.positions[post.id] = if (end) 0L else player.currentPosition
            }
            player.release()
        }
    }
    LaunchedEffect(player, Playback.covered) { if (Playback.covered && !slideshow) player.pause() }
    return player
}

private val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private fun speedText(s: Float) = if (s == s.toInt().toFloat()) "${s.toInt()}x" else "${s}x"

/**
 * The picture plus its controls. Tap shows or hides them; double-tap the left or right half
 * to jump 10 seconds back or forward.
 */
@Composable
fun VideoView(
    player: ExoPlayer,
    post: Post,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }      // restarts the auto-hide timer
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    var speedMenu by remember { mutableStateOf(false) }
    val view = LocalView.current

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            buffering = player.playbackState == Player.STATE_BUFFERING
            failed = player.playerError != null
            delay(200)
        }
    }
    LaunchedEffect(controls, playing, touched, speedMenu) {
        if (controls && playing && !speedMenu) { delay(3000); controls = false }
    }
    DisposableEffect(playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }

    fun seekBy(ms: Long) {
        val end = if (duration > 0) duration else Long.MAX_VALUE
        player.seekTo((player.currentPosition + ms).coerceIn(0L, end))
        touched++
    }
    fun playPause() {
        if (player.playbackState == Player.STATE_ENDED) { player.seekTo(0); player.play() }
        else if (player.playWhenReady) player.pause() else player.play()
        playing = player.playWhenReady
        touched++
    }

    Box(
        modifier.background(Color.Black).pointerInput(player) {
            detectTapGestures(
                onTap = { controls = !controls },
                onDoubleTap = { at -> seekBy(if (at.x < size.width / 2) -10_000 else 10_000) },
            )
        },
        Alignment.Center,
    ) {
        VideoSurface(player, post)

        if (buffering && !failed) CircularProgressIndicator(color = Color.White)
        if (failed) {
            Text(
                "Couldn't play this video. Tap to retry.",
                Modifier.background(Color(0xCC000000)).clickable { player.prepare(); player.play() }.padding(16.dp),
                color = Color.White,
            )
        }

        AnimatedVisibility(controls && !failed, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x55000000))) {
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(44) { IconButton(onClick = { seekBy(-10_000) }) { Icon(Icons.Filled.Replay10, "Back 10 seconds", tint = Color.White) } }
                    RoundButton(62) {
                        IconButton(onClick = { playPause() }, modifier = Modifier.size(62.dp)) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play",
                                Modifier.size(38.dp), tint = Color.White,
                            )
                        }
                    }
                    RoundButton(44) { IconButton(onClick = { seekBy(10_000) }) { Icon(Icons.Filled.Forward10, "Forward 10 seconds", tint = Color.White) } }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    val shown = scrubbing ?: if (duration > 0) position.toFloat() / duration else 0f
                    Slider(
                        value = shown.coerceIn(0f, 1f),
                        onValueChange = { scrubbing = it; touched++ },
                        onValueChangeFinished = {
                            scrubbing?.let { if (duration > 0) { player.seekTo((it * duration).toLong()); position = (it * duration).toLong() } }
                            scrubbing = null
                        },
                        colors = SliderDefaults.colors(thumbColor = PinRed, activeTrackColor = PinRed, inactiveTrackColor = Color(0x66FFFFFF)),
                        modifier = Modifier.height(32.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val at = scrubbing?.let { (it * duration).toLong() } ?: position
                        Text("${formatTime(at)} / ${formatTime(duration)}", Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
                        Box {
                            Text(
                                speedText(Playback.speed),
                                Modifier.clip(CircleShape).clickable { speedMenu = true }.padding(horizontal = 10.dp, vertical = 10.dp),
                                color = Color.White, fontWeight = FontWeight.Bold,
                            )
                            DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                                speeds.forEach { s ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                speedText(s), color = if (s == Playback.speed) PinRed else TextColor,
                                                fontWeight = if (s == Playback.speed) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = { Playback.speed = s; player.setPlaybackSpeed(s); speedMenu = false },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = {
                            Playback.loop = !Playback.loop
                            player.repeatMode = if (Playback.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                            touched++
                        }) { Icon(Icons.Filled.Repeat, "Loop", tint = if (Playback.loop) PinRed else Color.White) }
                        IconButton(onClick = {
                            Playback.muted = !Playback.muted
                            player.volume = if (Playback.muted) 0f else 1f
                            touched++
                        }) {
                            Icon(
                                if (Playback.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                if (Playback.muted) "Unmute" else "Mute", tint = Color.White,
                            )
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(
                                if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                if (fullscreen) "Exit fullscreen" else "Fullscreen", tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Just the moving picture, as large as fits, with no controls. */
@Composable
fun VideoSurface(player: ExoPlayer, post: Post) {
    val ratio = if (post.width > 0 && post.height > 0) post.width.toFloat() / post.height else 16f / 9f
    BoxFit(ratio) { fit ->
        // a new view for each player, so the slideshow can go from one video to the next
        key(player) {
            AndroidView(
                factory = { TextureView(it).also { texture -> player.setVideoTextureView(texture) } },
                onRelease = { player.clearVideoTextureView(it) },
                modifier = fit,
            )
        }
    }
}

@Composable
private fun RoundButton(size: Int, content: @Composable () -> Unit) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0x77000000)), Alignment.Center) { content() }
}

/** Gives [content] the largest size with [ratio] that fits in the space. */
@Composable
private fun BoxFit(ratio: Float, content: @Composable (Modifier) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        val tall = ratio < maxWidth.value / maxHeight.value
        content(Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = tall))
    }
}

/** The video over the whole screen, system bars hidden; wide videos turn the screen sideways. */
@Composable
fun FullscreenVideo(player: ExoPlayer, post: Post, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    DisposableEffect(Unit) {
        val activity = ctx as? Activity
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        if (post.width > post.height) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    VideoView(player, post, fullscreen = true, onToggleFullscreen = onExit, modifier = Modifier.fillMaxSize())
}
