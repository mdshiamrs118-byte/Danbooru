package com.example.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.danbooru.AppSettings
import com.example.danbooru.FeedViewModel
import com.example.danbooru.Library
import com.example.danbooru.Post
import com.example.danbooru.gridUrl
import com.example.danbooru.ratio
import com.example.danbooru.title

private val chips = listOf(
    "All" to "", "1girl" to "1girl", "Scenery" to "scenery", "Cat" to "cat",
    "Genshin" to "genshin_impact", "Minecraft" to "minecraft", "Original" to "original",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: FeedViewModel, onOpen: (Post) -> Unit, onMore: (Post) -> Unit) {
    val state = rememberLazyStaggeredGridState()
    val nearEnd by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, vm.posts.size) { if (nearEnd && AppSettings.endless) vm.loadMore() }
    LaunchedEffect(vm.tags) { state.scrollToItem(0) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Header()
        ChipRow(selected = vm.tags, onSelect = vm::search)
        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = vm::refresh,
            modifier = Modifier.weight(1f),
        ) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(AppSettings.columns),
                state = state,
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalItemSpacing = 6.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(vm.posts, key = { it.id }) { PinCard(it, onOpen, onMore) }
                if (!AppSettings.endless && !vm.endReached && !vm.loading && vm.posts.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) {
                            TextButton(onClick = vm::loadMore) { Text("Load more") }
                        }
                    }
                }
                vm.error?.let { msg ->
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(msg, color = Color.Gray)
                            TextButton(onClick = { vm.loadMore().also { if (vm.posts.isEmpty()) vm.refresh() } }) { Text("Retry") }
                        }
                    }
                }
                if (vm.loading && !vm.refreshing) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(PinRed), Alignment.Center) {
            Text("D", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Text("Danbooru", Modifier.padding(start = 8.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChipRow(selected: String, onSelect: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(chips) { (label, tag) ->
            val on = tag == selected
            Column(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(tag) }.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(label, fontSize = 17.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                Box(Modifier.padding(top = 4.dp).size(width = 24.dp, height = 2.dp).background(if (on) Color.Black else Color.Transparent))
            }
        }
    }
}

@Composable
fun PinCard(post: Post, onOpen: (Post) -> Unit, onMore: (Post) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.clickable { onOpen(post) }) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(Library.file(post.id) ?: post.gridUrl).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(post.ratio).clip(RoundedCornerShape(16.dp)).background(PinGray),
        )
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(post.title, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { onMore(post) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.MoreHoriz, contentDescription = "More", modifier = Modifier.size(20.dp))
            }
        }
    }
}
