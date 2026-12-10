package com.rs118.danbooru.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.dp
import com.rs118.danbooru.Selection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Watches one grid: [connection] goes on the grid, [ToTopButton] shows the button. */
class ToTop(val grid: LazyStaggeredGridState) {
    var scrollingUp by mutableStateOf(false)

    /** Finger moving down = going back up the list. Flings and automatic scrolling are not counted. */
    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) {
                if (available.y > 4f) scrollingUp = true
                else if (available.y < -4f) scrollingUp = false
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberToTop(grid: LazyStaggeredGridState): ToTop = remember(grid) { ToTop(grid) }

/** Shown after scrolling up; goes away on scrolling down, at the top, or after a short rest. */
@Composable
fun ToTopButton(toTop: ToTop, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val grid = toTop.grid
    val atTop by remember(grid) {
        derivedStateOf { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0 }
    }
    LaunchedEffect(toTop, toTop.scrollingUp, grid.isScrollInProgress) {
        if (toTop.scrollingUp && !grid.isScrollInProgress) {
            delay(2500)
            toTop.scrollingUp = false
        }
    }
    AnimatedVisibility(
        visible = toTop.scrollingUp && !atTop && !Selection.active,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.6f),
        exit = fadeOut() + scaleOut(targetScale = 0.6f),
    ) {
        Box(
            Modifier.padding(6.dp).size(48.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(PinGray)
                .clickable {
                    toTop.scrollingUp = false
                    scope.launch {
                        // far down: jump most of the way, then glide
                        if (grid.firstVisibleItemIndex > 20) grid.scrollToItem(12)
                        grid.animateScrollToItem(0)
                    }
                },
            Alignment.Center,
        ) { Icon(Icons.Filled.KeyboardArrowUp, "Scroll to top", Modifier.size(30.dp), tint = TextColor) }
    }
}

/**
 * For a page with a top bar over a grid: the bar hides when the finger moves up (the grid goes forward)
 * and comes back when it moves down or the grid is at the top. [connection] goes on the page.
 */
class Bars(val grid: LazyStaggeredGridState) {
    var visible by mutableStateOf(true)

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < -6f) visible = false
            else if (available.y > 6f) visible = true
            return Offset.Zero
        }
    }
}

@Composable
fun rememberBars(grid: LazyStaggeredGridState): Bars {
    val bars = remember(grid) { Bars(grid) }
    val atTop by remember(grid) {
        derivedStateOf { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0 }
    }
    LaunchedEffect(atTop) { if (atTop) bars.visible = true }
    return bars
}
