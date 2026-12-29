package com.rs118.danbooru.ui

import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.CircularProgressIndicator
import com.rs118.danbooru.Themes
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post

/** Saved images. Works fully offline. */
@Composable
fun SavedScreen(onBack: () -> Unit, onOpen: (List<Post>, Post) -> Unit, onMore: (Post) -> Unit) {
    val view = rememberViewOptions("saved")
    val entries = view.rememberEntries(Library.posts)
    val grid = rememberLazyStaggeredGridState()
    val toTop = rememberToTop(grid)
    val bars = rememberBars(grid)
    Box(Modifier.fillMaxSize().background(AppBackground).nestedScroll(bars.connection)) {
        Column(Modifier.fillMaxSize()) {
            // hides while scrolling down, comes back when scrolling up
            AnimatedVisibility(bars.visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.background(AppBackground).statusBarsPadding()) {
                    TitleBar("Saved", onBack) { Text("${Library.posts.size}", Modifier.padding(end = 16.dp), color = Muted) }
                    GalleryAccessCard()
                    if (Library.posts.isNotEmpty()) ViewBar(view, Library.posts)
                }
            }
            if (!Library.loaded) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            } else if (Library.posts.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                    Text(
                        "Nothing saved yet.\nTap Download on an image or video to keep it here, even offline.",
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
                    viewItems(entries) { p -> PinCard(p, { onOpen(view.posts(Library.posts), it) }, onMore) }
                }
            }
        }
        ToTopButton(toTop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp))
        if (!bars.visible) StatusScrim(Modifier.align(Alignment.TopStart))
    }
}
