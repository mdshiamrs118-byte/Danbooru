package com.example.danbooru.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.danbooru.Actions
import com.example.danbooru.DanbooruApi
import com.example.danbooru.Post
import com.example.danbooru.detailUrl
import com.example.danbooru.ratio
import com.example.danbooru.relatedTag
import com.example.danbooru.title
import com.example.danbooru.usable

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    post: Post,
    onBack: () -> Unit,
    onTag: (String) -> Unit,
    onOpenPost: (Post) -> Unit,
    onMore: (Post) -> Unit,
) {
    key(post.id) {
        val ctx = LocalContext.current
        var zoom by remember { mutableStateOf(false) }
        val related by produceState<List<Post>>(emptyList(), post.id) {
            value = try {
                DanbooruApi.posts(post.relatedTag, 1).filter { it.usable && it.id != post.id }
            } catch (e: Exception) {
                emptyList()
            }
        }

        Box(Modifier.fillMaxSize().background(Color.White)) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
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
                                .clip(RoundedCornerShape(28.dp)).background(PinGray)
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
                        FlowRow(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            post.general.split(' ').filter { it.isNotBlank() }.take(40).forEach { tag ->
                                Text(
                                    tag.replace('_', ' '),
                                    fontSize = 14.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                                        .clickable { onTag(tag) }.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                        Text("More to explore", Modifier.padding(start = 12.dp, top = 12.dp, bottom = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                items(related, key = { it.id }) { PinCard(it, onOpenPost, onMore) }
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
