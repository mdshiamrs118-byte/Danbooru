package com.rs118.danbooru.ui

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.filled.PlayArrow
import com.rs118.danbooru.isVideo
import com.rs118.danbooru.Themes
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.rs118.danbooru.Selection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.rs118.danbooru.R
import androidx.compose.foundation.layout.height
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.FeedViewModel
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import com.rs118.danbooru.gridUrl
import com.rs118.danbooru.ratio
import com.rs118.danbooru.title

/** kind: 0 = All, 1 = For You, 2 = a tag */
private data class Chip(val label: String, val kind: Int, val tag: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: FeedViewModel,
    state: LazyStaggeredGridState,
    barsVisible: Boolean,
    onBarsVisible: (Boolean) -> Unit,
    onOpen: (Post) -> Unit,
    onMore: (Post) -> Unit,
    onSeeAllTags: () -> Unit,
    onForYou: () -> Unit,
    onTag: (String) -> Unit,
) {
    val atTop by remember {
        derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }
    }
    val toTop = rememberToTop(state)
    val scope = rememberCoroutineScope()
    LaunchedEffect(atTop) { if (atTop) onBarsVisible(true) }

    // finger moves up (feed goes forward) -> hide the bars; finger moves down -> show them again
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f) onBarsVisible(false)
                else if (available.y > 6f) onBarsVisible(true)
                return Offset.Zero
            }
        }
    }

    // All is this page; For You and the tags each open a page of their own
    val chips = buildList {
        add(Chip("All", 0, ""))
        add(Chip("For You", 1, ""))
        Interests.chipTags().forEach { add(Chip(it.replace('_', ' '), 2, it)) }
        if (AppSettings.exploreChips) Interests.explore.forEach { t ->
            if (none { c -> c.tag == t }) add(Chip(t.replace('_', ' '), 2, t))
        }
    }

    Box(Modifier.fillMaxSize().nestedScroll(connection)) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = barsVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                // the top bar owns the status bar area while it is shown; once it hides, the feed uses that area too
                Column(Modifier.background(AppBackground).statusBarsPadding()) {
                    Header()
                    ChipRow(
                        chips = chips,
                        isSelected = { c -> c.kind == 0 },
                        onSelect = { c ->
                            when (c.kind) {
                                0 -> { Interests.shuffleChips(); scope.launch { state.animateScrollToItem(0) } }
                                1 -> { Interests.shuffleChips(); onForYou() }
                                else -> onTag(c.tag)
                            }
                        },
                        onSeeAll = onSeeAllTags,
                    )
                }
            }
            FeedGrid(vm, state, toTop, onOpen, onMore, bottomPad = 110.dp, Modifier.weight(1f))
        }
        // sits above the bottom buttons
        ToTopButton(toTop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
        // keeps the clock and battery readable while the feed runs under the status bar
        if (!barsVisible) StatusScrim(Modifier.align(Alignment.TopStart))
    }
}

/** Darkens the status bar area a little while a feed scrolls under it. */
@Composable
fun StatusScrim(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
            .background(Brush.verticalGradient(listOf(AppBackground.copy(alpha = 0.7f), Color.Transparent)))
    )
}

/** The posts of [vm] as a pull-to-refresh grid. Used by the home page and by every feed page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedGrid(
    vm: FeedViewModel,
    state: LazyStaggeredGridState,
    toTop: ToTop,
    onOpen: (Post) -> Unit,
    onMore: (Post) -> Unit,
    bottomPad: Dp,
    modifier: Modifier = Modifier,
    view: ViewOptions? = null,
) {
    val entries = view?.rememberEntries(vm.posts)
    val nearEnd by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, vm.posts.size) { if (nearEnd && AppSettings.endless) vm.loadMore() }
    PullToRefreshBox(
        isRefreshing = vm.refreshing,
        onRefresh = { Interests.shuffleChips(); view?.reshuffle(); vm.refresh() },
        modifier = modifier,
    ) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(AppSettings.columns),
            state = state,
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = bottomPad),
            horizontalArrangement = Arrangement.spacedBy(Themes.current.gap.dp),
            verticalItemSpacing = Themes.current.gap.dp,
            modifier = Modifier.fillMaxSize().nestedScroll(toTop.connection),
        ) {
            if (vm.forYou && Interests.visible().none { it.enabled }) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Text(
                        "Nothing learned yet, so this shows popular posts. Favorite or download some, search, or add tags in Settings > Recommendations to shape it.",
                        Modifier.padding(12.dp), color = Muted, fontSize = 14.sp,
                    )
                }
            }
            if (entries != null) viewItems(entries) { PinCard(it, onOpen, onMore) }
            else items(vm.posts, key = { it.id }) { PinCard(it, onOpen, onMore) }
            if (vm.tags.startsWith("id:") && vm.posts.isEmpty() && !vm.loading && vm.error == null) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Text(
                        "Nothing to show for this ID. The post may not exist, may not have an image or video, or its rating is turned off in Settings.",
                        Modifier.padding(24.dp), color = Muted,
                    )
                }
            }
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
                        ErrorText(msg)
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

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.ic_logo), contentDescription = "Danbooru", modifier = Modifier.height(28.dp))
        Text("Danbooru", Modifier.padding(start = 8.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChipRow(chips: List<Chip>, isSelected: (Chip) -> Boolean, onSelect: (Chip) -> Unit, onSeeAll: () -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(chips, key = { "${it.kind}:${it.tag}" }) { chip ->
            val on = isSelected(chip)
            Column(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(chip) }.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(chip.label, fontSize = 17.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                Box(Modifier.padding(top = 4.dp).size(width = 24.dp, height = 2.dp).background(if (on) TextColor else Color.Transparent))
            }
        }
        // last item: opens the full Tags page
        item(key = "see_all") {
            Column(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSeeAll).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("See All", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PinRed)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = PinRed)
                }
                Box(Modifier.padding(top = 4.dp).size(width = 24.dp, height = 2.dp))
            }
        }
    }
}

/** An image in a grid. Hold = round menu, swipe sideways = start selecting; while selecting, a tap adds or removes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PinCard(post: Post, onOpen: (Post) -> Unit, onMore: (Post) -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val selecting = Selection.active
    val selected = Selection.has(post.id)
    val corner = Themes.current.radius.dp
    val scale by animateFloatAsState(if (selected) 0.93f else 1f, label = "selected")
    var origin by remember { mutableStateOf(Offset.Zero) }
    var cardW by remember { mutableIntStateOf(0) }
    Column(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .onGloballyPositioned { origin = it.positionInRoot(); cardW = it.size.width }
            .pointerInput(post.id) {
                // Hold = the round menu. Swipe sideways = start selecting. Up/down is left to the grid, a tap to the click below.
                val slop = viewConfiguration.touchSlop
                val trigger = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var moved = Offset.Zero
                    var phase = 0                  // 0 undecided, 1 sideways, 2 up/down or ended
                    val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: run { phase = 2; return@withTimeoutOrNull }
                            if (ch.changedToUpIgnoreConsumed()) { phase = 2; return@withTimeoutOrNull }
                            moved += ch.positionChange()
                            if (moved.getDistance() > slop) {
                                phase = if (kotlin.math.abs(moved.x) > kotlin.math.abs(moved.y)) 1 else 2
                                return@withTimeoutOrNull
                            }
                        }
                    }
                    if (held == null && phase == 0) {
                        if (Selection.active) return@awaitEachGesture          // while selecting a hold does nothing
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        Radial.begin(post, origin + down.position, origin, cardW)
                        var done = false
                        while (!done) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null) { Radial.cancel(); break }
                            ch.consume()                                         // the grid and the tap must not see it
                            if (ch.changedToUpIgnoreConsumed()) { Radial.finish(ctx); done = true }
                            else Radial.move(origin + ch.position)
                        }
                    } else if (phase == 1) {
                        var picked = false
                        while (true) {
                            if (!picked && kotlin.math.abs(moved.x) > trigger) {
                                picked = true
                                if (!Selection.has(post.id)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    Selection.toggle(post)
                                }
                            }
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (ch.changedToUpIgnoreConsumed()) break
                            moved += ch.positionChange()
                        }
                    }
                }
            }
            .clickable { if (selecting) Selection.toggle(post) else onOpen(post) }
    ) {
        Box {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(Library.picture(post, post.gridUrl)).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(post.ratio).downloadRing(post.id, corner)
                    .clip(RoundedCornerShape(corner)).background(PinGray),
            )
            if (post.isVideo) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(8.dp).size(28.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    Alignment.Center,
                ) { Icon(Icons.Filled.PlayArrow, "Video", Modifier.size(18.dp), tint = Color.White) }
            }
            if (selecting) {
                if (selected) {
                    Box(
                        Modifier.matchParentSize().clip(RoundedCornerShape(corner))
                            .background(Color.Black.copy(alpha = 0.25f))
                            .border(3.dp, PinRed, RoundedCornerShape(corner))
                    )
                }
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(26.dp).clip(CircleShape)
                        .background(if (selected) PinRed else Color.Black.copy(alpha = 0.35f))
                        .border(2.dp, Color.White, CircleShape),
                    Alignment.Center,
                ) {
                    if (selected) Icon(Icons.Filled.Check, "Selected", Modifier.size(16.dp), tint = Color.White)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (Themes.current.titles) post.title else "", Modifier.weight(1f),
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            // hidden but keeps its space while selecting, so the grid does not jump
            IconButton(
                onClick = { onMore(post) },
                enabled = !selecting,
                modifier = Modifier.size(32.dp).alpha(if (selecting) 0f else 1f),
            ) {
                Icon(Icons.Filled.MoreHoriz, contentDescription = "More", modifier = Modifier.size(20.dp))
            }
        }
    }
}
