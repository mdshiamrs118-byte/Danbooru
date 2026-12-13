package com.rs118.danbooru.ui

import com.rs118.danbooru.isVideo
import com.rs118.danbooru.Themes
import com.rs118.danbooru.Downloads
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.tagList
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.LocalContentColor
import com.rs118.danbooru.Actions
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Favorites
import com.rs118.danbooru.Library
import com.rs118.danbooru.Session
import com.rs118.danbooru.Post
import com.rs118.danbooru.RelatedFeed
import com.rs118.danbooru.detailUrl
import com.rs118.danbooru.ratio
import com.rs118.danbooru.title
import kotlin.math.abs
import kotlinx.coroutines.launch

/** [onSwipe] gets +1 (next) or -1 (previous); returns true if it switched to another post. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    post: Post,
    feed: RelatedFeed,
    gridState: LazyStaggeredGridState,
    onBack: () -> Unit,
    onOpenPost: (Post) -> Unit,
    onMore: (Post) -> Unit,
    onSwipe: (Int) -> Boolean,
    onSearchTag: (String) -> Unit,
) {
    key(post.id) {
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        var zoom by remember { mutableStateOf(false) }
        val dx = remember { Animatable(0f) }
        val thresholdPx = with(LocalDensity.current) { 90.dp.toPx() }

        val saved = Library.posts.any { it.id == post.id }
        val fav = Favorites.isFavorite(post.id)
        LaunchedEffect(post.id, Session.loggedIn) { Favorites.check(post.id) }

        val player = if (post.isVideo) rememberVideoPlayer(post) else null
        var fullscreen by remember { mutableStateOf(false) }
        // scrolled down to "More to explore": don't keep playing out of sight
        val scrolledPast by remember(gridState) { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
        LaunchedEffect(scrolledPast) { if (scrolledPast) player?.pause() }

        var related by remember { mutableStateOf<List<String>>(emptyList()) }
        LaunchedEffect(post.id) {
            val own = (post.artist.tagList() + post.character.tagList() + post.copyright.tagList() + post.general.tagList()).toSet()
            val seed = post.character.tagList().firstOrNull() ?: post.copyright.tagList().firstOrNull()
                ?: post.artist.tagList().firstOrNull() ?: post.general.tagList().firstOrNull()
            if (seed != null) {
                try { related = DanbooruApi.relatedTags(seed).filter { it !in own }.take(16) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { }
            }
        }
        val toTop = rememberToTop(gridState)
        val nearEnd by remember(gridState) {
            derivedStateOf {
                val info = gridState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
            }
        }
        LaunchedEffect(nearEnd, feed.posts.size) { if (nearEnd) feed.loadMore() }

        var tint by remember { mutableStateOf<Color?>(null) }
        val backdrop by animateColorAsState(
            if (AppSettings.colorBackdrop && tint != null) lerp(AppBackground, tint!!, 0.3f) else AppBackground,
            label = "backdrop",
        )
        Box(Modifier.fillMaxSize().background(backdrop)) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(AppSettings.columns),
                state = gridState,
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(Themes.current.gap.dp),
                verticalItemSpacing = Themes.current.gap.dp,
                modifier = Modifier.fillMaxSize().statusBarsPadding().nestedScroll(toTop.connection),
            ) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth()) {
                        // swipe sideways for the previous or next post
                        val media = Modifier.fillMaxWidth().aspectRatio(post.ratio)
                                .graphicsLayer { translationX = dx.value }
                                .downloadRing(post.id, 28.dp)
                                .clip(RoundedCornerShape(28.dp)).background(PinGray)
                                .pointerInput(post.id) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            val d = dx.value
                                            scope.launch {
                                                val switched = abs(d) > thresholdPx && onSwipe(if (d < 0) 1 else -1)
                                                if (!switched) dx.animateTo(0f)
                                            }
                                        },
                                        onDragCancel = { scope.launch { dx.animateTo(0f) } },
                                        onHorizontalDrag = { change, amount ->
                                            change.consume()
                                            scope.launch { dx.snapTo(dx.value + amount) }
                                        },
                                    )
                                }
                        if (player == null) {
                            AsyncImage(
                                model = Library.local(post.id) ?: post.detailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                onSuccess = { s -> if (AppSettings.colorBackdrop) scope.launch { tint = dominantColor(s.result.drawable) } },
                                modifier = media.clickable { zoom = true },
                            )
                        } else if (!fullscreen) {
                            VideoView(player, post, fullscreen = false, onToggleFullscreen = { fullscreen = true }, modifier = media)
                        } else {
                            Box(media)
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { Favorites.toggle(post) }) {
                                Icon(
                                    if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, "Favorite",
                                    Modifier.size(26.dp), tint = if (fav) PinRed else LocalContentColor.current,
                                )
                            }
                            Text("${post.score}", Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { Actions.share(ctx, post) }) { Icon(Icons.Outlined.Share, "Share") }
                            IconButton(onClick = { onMore(post) }) { Icon(Icons.Filled.MoreHoriz, "More") }
                            Spacer(Modifier.weight(1f))
                            val task = Downloads.task(post.id)
                            DownloadButton(saved = saved, progress = task?.fraction, queued = task?.running == false) {
                                Library.save(post)
                            }
                        }
                        Text(post.title, Modifier.padding(horizontal = 12.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        val sub = listOf(post.character, post.copyright).filter { it.isNotBlank() }
                            .joinToString(" · ") { it.split(' ').take(3).joinToString(", ").replace('_', ' ') }
                        if (sub.isNotBlank()) Text(sub, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = Muted)
                        if (related.isNotEmpty()) {
                            Text("Related tags", Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp), fontSize = 14.sp, color = Muted)
                            androidx.compose.foundation.lazy.LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(related, key = { it }) { t ->
                                    Text(
                                        t.replace('_', ' '), fontSize = 15.sp, maxLines = 1,
                                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                                            .clickable { onSearchTag(t) }.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                        Text("More to explore", Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                items(feed.posts, key = { it.id }) { PinCard(it, onOpenPost, onMore) }
                if (feed.loading && !feed.done) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        }
                    }
                }
            }

            ToTopButton(toTop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp))

            Box(
                Modifier.statusBarsPadding().padding(12.dp).size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(PinGray.copy(alpha = 0.9f)).clickable(onClick = onBack),
                Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }

            if (player != null && fullscreen) {
                BackHandler { fullscreen = false }
                FullscreenVideo(player, post, onExit = { fullscreen = false })
            }

            if (zoom) {
                BackHandler { zoom = false }
                ZoomViewer(post, onClose = { zoom = false })
            }
        }
    }
}

/** Full screen picture: pinch to zoom around your fingers, drag to move, double-tap to zoom in on that spot or back out. */
@Composable
private fun ZoomViewer(post: Post, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val off = remember { Animatable(Offset.Zero, OffsetConverter) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    // keeps the picture from being dragged out of the screen
    fun clamp(o: Offset, s: Float): Offset {
        val mx = box.width * (s - 1f) / 2f
        val my = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { box = it }) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(Library.local(post.id) ?: post.fileUrl ?: post.detailUrl).size(2400).build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { tap ->
                        scope.launch {
                            if (scale.value > 1.05f) {
                                launch { scale.animateTo(1f) }
                                off.animateTo(Offset.Zero)
                            } else {
                                val target = 2.5f
                                val c = tap - Offset(box.width / 2f, box.height / 2f)
                                val to = clamp(c * (-(target - 1f)), target)
                                launch { scale.animateTo(target) }
                                off.animateTo(to)
                            }
                        }
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoomChange, _ ->
                        val old = scale.value
                        val next = (old * zoomChange).coerceIn(1f, 8f)
                        val c = centroid - Offset(box.width / 2f, box.height / 2f)
                        // the point under the fingers stays under the fingers while zooming
                        val moved = (off.value - c) * (next / old) + c + pan
                        scope.launch {
                            scale.snapTo(next)
                            off.snapTo(if (next > 1f) clamp(moved, next) else Offset.Zero)
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale.value; scaleY = scale.value
                    translationX = off.value.x; translationY = off.value.y
                },
        )
        IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(8.dp)) {
            Icon(Icons.Filled.Close, "Close", tint = Color.White)
        }
    }
}

private val OffsetConverter = TwoWayConverter<Offset, AnimationVector2D>(
    convertToVector = { AnimationVector2D(it.x, it.y) },
    convertFromVector = { Offset(it.v1, it.v2) },
)

/** The main colour of a loaded picture (more saturated pixels count more), or null when it can't be read. */
private suspend fun dominantColor(d: android.graphics.drawable.Drawable): Color? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
    runCatching {
        val src = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching null
        val readable = src.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return@runCatching null
        val small = android.graphics.Bitmap.createScaledBitmap(readable, 16, 16, true)
        var r = 0.0; var g = 0.0; var b = 0.0; var total = 0.0
        val hsv = FloatArray(3)
        for (y in 0 until 16) for (x in 0 until 16) {
            val px = small.getPixel(x, y)
            android.graphics.Color.colorToHSV(px, hsv)
            val w = 0.15 + hsv[1]
            r += android.graphics.Color.red(px) * w
            g += android.graphics.Color.green(px) * w
            b += android.graphics.Color.blue(px) * w
            total += w
        }
        if (total <= 0.0) null else Color((r / total).toInt(), (g / total).toInt(), (b / total).toInt())
    }.getOrNull()
}
