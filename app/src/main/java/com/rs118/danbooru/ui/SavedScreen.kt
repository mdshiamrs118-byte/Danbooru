package com.rs118.danbooru.ui

import com.rs118.danbooru.Themes
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post

/** Saved images. Works fully offline. */
@Composable
fun SavedScreen(onBack: () -> Unit, onOpen: (Post) -> Unit, onMore: (Post) -> Unit) {
    val grid = rememberLazyStaggeredGridState()
    val toTop = rememberToTop(grid)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Saved", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${Library.posts.size}", color = Muted)
            }
            GalleryAccessCard()
            if (Library.posts.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                    Text(
                        "Nothing saved yet.\nTap Download on an image to keep it here, even offline.",
                        textAlign = TextAlign.Center, color = Muted,
                    )
                }
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(AppSettings.columns),
                    state = grid,
                    contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(Themes.current.gap.dp),
                    verticalItemSpacing = Themes.current.gap.dp,
                    modifier = Modifier.fillMaxSize().nestedScroll(toTop.connection),
                ) {
                    items(Library.posts, key = { it.id }) { PinCard(it, onOpen, onMore) }
                }
            }
        }
        ToTopButton(toTop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp))
    }
}
