package com.example.danbooru.ui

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
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.LocalContentColor
import com.example.danbooru.Actions
import com.example.danbooru.AppSettings
import com.example.danbooru.DanbooruApi
import com.example.danbooru.Favorites
import com.example.danbooru.Interests
import com.example.danbooru.Library
import com.example.danbooru.Session
import kotlinx.coroutines.CancellationException
import com.example.danbooru.Post
import com.example.danbooru.RelatedFeed
import com.example.danbooru.detailUrl
import com.example.danbooru.ratio
import com.example.danbooru.tagList
import com.example.danbooru.title
import kotlin.math.abs
import kotlinx.coroutines.launch

/** [onSwipe] gets +1 (next) or -1 (previous); returns true if it switched to another post. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    post: Post,
    feed: RelatedFeed,
    onBack: () -> Unit,
    onOpenPost: (Post) -> Unit,
    onMore: (Post) -> Unit,
    onSwipe: (Int) -> Boolean,
) {
    key(post.id) {
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        var zoom by remember { mutableStateOf(false) }
        val dx = remember { Animatable(0f) }
        val thresholdPx = with(LocalDensity.current) { 90.dp.toPx() }

        val saved = Library.posts.any { it.id == post.id }
        var fav by remember { mutableStateOf(false) }
        LaunchedEffect(post.id, Session.loggedIn) {
            fav = if (Session.loggedIn) {
                try {
                    DanbooruApi.isFavorite(post.id, Session.userId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
            } else false
        }

        val gridState = rememberLazyStaggeredGridState()
        val nearEnd by remember {
            derivedStateOf {
                val info = gridState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
            }
        }
        LaunchedEffect(nearEnd, feed.posts.size) { if (nearEnd) feed.loadMore() }

        Box(Modifier.fillMaxSize().background(Color.White)) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(AppSettings.columns),
                state = gridState,
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalItemSpacing = 6.dp,
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
            ) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = Library.file(post.id) ?: post.detailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(post.ratio)
                                .graphicsLayer { translationX = dx.value }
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
                                .clickable { zoom = true },
                        )
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                if (!Session.loggedIn) Library.toast("Log in to favorite posts")
                                else scope.launch {
                                    val target = !fav
                                    fav = target
                                    try {
                                        DanbooruApi.setFavorite(post.id, target)
                                        Favorites.set(post, target)
                                        Interests.likesChanged()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        fav = !target
                                        Library.toast("Couldn't update favorite")
                                    }
                                }
                            }) {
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
                            Button(
                                onClick = { Actions.download(ctx, post) },
                                colors = ButtonDefaults.buttonColors(containerColor = PinRed),
                                shape = RoundedCornerShape(24.dp),
                            ) { Text(if (saved) "Saved" else "Download", fontWeight = FontWeight.Bold) }
                        }
                        Text(post.title, Modifier.padding(horizontal = 12.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        val sub = listOf(post.character, post.copyright).filter { it.isNotBlank() }
                            .joinToString(" · ") { it.split(' ').take(3).joinToString(", ").replace('_', ' ') }
                        if (sub.isNotBlank()) Text(sub, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = Color.Gray)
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

            Box(
                Modifier.statusBarsPadding().padding(12.dp).size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE6F2F2F2)).clickable(onClick = onBack),
                Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }

            if (zoom) {
                BackHandler { zoom = false }
                ZoomViewer(post, onClose = { zoom = false })
            }
        }
    }
}

@Composable
private fun ZoomViewer(post: Post, onClose: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(Library.file(post.id) ?: post.fileUrl ?: post.detailUrl).size(2400).build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = 1f; off = Offset.Zero }) }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        scale = (scale * zoomChange).coerceIn(1f, 6f)
                        off = if (scale > 1f) off + pan else Offset.Zero
                    }
                }
                .graphicsLayer {
                    scaleX = scale; scaleY = scale
                    translationX = off.x; translationY = off.y
                },
        )
        IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(8.dp)) {
            Icon(Icons.Filled.Close, "Close", tint = Color.White)
        }
    }
}
