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
import com.example.danbooru.Actions
import com.example.danbooru.Post
import com.example.danbooru.RelatedFeed
import com.example.danbooru.detailUrl
import com.example.danbooru.ratio
import com.example.danbooru.tagList
import com.example.danbooru.title
import kotlin.math.abs
import kotlinx.coroutines.launch

private data class TagGroup(val title: String, val tags: List<String>, val color: Color, val open: Boolean)

/** [onSwipe] gets +1 (next) or -1 (previous); returns true if it switched to another post. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    post: Post,
    feed: RelatedFeed,
    onBack: () -> Unit,
    onTag: (String) -> Unit,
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

        val gridState = rememberLazyStaggeredGridState()
        val nearEnd by remember {
            derivedStateOf {
                val info = gridState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
            }
        }
        LaunchedEffect(nearEnd, feed.posts.size) { if (nearEnd) feed.loadMore() }

        val groups = remember(post.id) {
            listOf(
                TagGroup("Artist", post.artist.tagList(), Color(0xFFC00004), true),
                TagGroup("Copyright", post.copyright.tagList(), Color(0xFFA800AA), true),
                TagGroup("Character", post.character.tagList(), Color(0xFF00AB2C), true),
                TagGroup("General", post.general.tagList(), Color(0xFF0075F8), true),
                TagGroup("Meta", post.meta.tagList(), Color(0xFFD97B00), false),
            ).filter { it.tags.isNotEmpty() }
        }

        Box(Modifier.fillMaxSize().background(Color.White)) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalItemSpacing = 6.dp,
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
            ) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = post.detailUrl,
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
                            Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(26.dp))
                            Text("${post.score}", Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { Actions.share(ctx, post) }) { Icon(Icons.Outlined.Share, "Share") }
                            IconButton(onClick = { onMore(post) }) { Icon(Icons.Filled.MoreHoriz, "More") }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { Actions.download(ctx, post) },
                                colors = ButtonDefaults.buttonColors(containerColor = PinRed),
                                shape = RoundedCornerShape(24.dp),
                            ) { Text("Download", fontWeight = FontWeight.Bold) }
                        }
                        Text(post.title, Modifier.padding(horizontal = 12.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        val sub = listOf(post.character, post.copyright).filter { it.isNotBlank() }
                            .joinToString(" · ") { it.split(' ').take(3).joinToString(", ").replace('_', ' ') }
                        if (sub.isNotBlank()) Text(sub, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = Color.Gray)
                        Spacer(Modifier.size(4.dp))
                        groups.forEach { TagSection(it, onTag) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSection(g: TagGroup, onTag: (String) -> Unit) {
    var open by remember { mutableStateOf(g.open) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${g.title} (${g.tags.size})", Modifier.weight(1f), color = g.color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Collapse" else "Expand")
        }
        if (open) {
            FlowRow(
                Modifier.padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                g.tags.forEach { tag ->
                    Text(
                        tag.replace('_', ' '),
                        color = g.color,
                        fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                            .clickable { onTag(tag) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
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
            model = ImageRequest.Builder(LocalContext.current).data(post.fileUrl ?: post.detailUrl).size(2400).build(),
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
