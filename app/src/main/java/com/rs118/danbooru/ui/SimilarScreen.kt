package com.rs118.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.Post
import com.rs118.danbooru.Themes
import com.rs118.danbooru.usable
import kotlinx.coroutines.CancellationException

/** Posts that look like [post]. */
@Composable
fun SimilarScreen(post: Post, onBack: () -> Unit, onOpen: (List<Post>, Post) -> Unit, onMore: (Post) -> Unit) {
    var results by remember(post.id) { mutableStateOf<List<DanbooruApi.Similar>?>(null) }
    var exact by remember(post.id) { mutableStateOf(true) }
    var failed by remember(post.id) { mutableStateOf(false) }
    var attempt by remember(post.id) { mutableStateOf(0) }
    LaunchedEffect(post.id, attempt) {
        failed = false
        results = null
        try {
            val (list, real) = DanbooruApi.similar(post)
            results = list.filter { it.post.usable && AppSettings.allows(it.post.rating) }
            exact = real
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Similar to #${post.id}", onBack)
        val list = results
        when {
            failed -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Couldn't load similar images. Check your connection.", textAlign = TextAlign.Center, color = Muted)
                    TextButton(onClick = { attempt++ }) { Text("Retry") }
                }
            }
            list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text("Nothing similar found.", textAlign = TextAlign.Center, color = Muted)
            }
            else -> {
                Text(
                    if (exact) "Matched by how the pictures look" else "Image match isn't available, so these share the artist or character",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = Muted, fontSize = 13.sp,
                )
                val posts = list.map { it.post }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(AppSettings.columns),
                    contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(Themes.current.gap.dp),
                    verticalItemSpacing = Themes.current.gap.dp,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(posts, key = { it.id }) { p -> PinCard(p, { onOpen(posts, it) }, onMore) }
                }
            }
        }
    }
}
