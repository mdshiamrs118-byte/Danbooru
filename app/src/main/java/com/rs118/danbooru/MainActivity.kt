package com.rs118.danbooru

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import com.rs118.danbooru.ui.BackupScreen
import com.rs118.danbooru.ui.Playback
import com.rs118.danbooru.ui.ThemeScreen
import com.rs118.danbooru.ui.AppBackground
import com.rs118.danbooru.ui.DownloadsScreen
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import android.graphics.Color as AColor
import android.os.Bundle
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rs118.danbooru.ui.AccountScreen
import com.rs118.danbooru.ui.BottomNav
import com.rs118.danbooru.ui.DetailScreen
import com.rs118.danbooru.ui.HomeScreen
import com.rs118.danbooru.ui.LoginScreen
import com.rs118.danbooru.ui.NoticePopup
import com.rs118.danbooru.ui.PinTheme
import com.rs118.danbooru.ui.PostSheet
import com.rs118.danbooru.ui.RecommendationsScreen
import com.rs118.danbooru.ui.SavedScreen
import com.rs118.danbooru.ui.SearchScreen
import com.rs118.danbooru.ui.SelectionBar
import com.rs118.danbooru.ui.SettingsScreen
import com.rs118.danbooru.ui.SlideshowScreen
import com.rs118.danbooru.ui.TagsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        Themes.init(this)
        Interests.init(this)
        Blocklist.init(this)
        Session.init(this)
        Library.init(this)
        Favorites.init(this)
        val light = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
        setContent { PinTheme { App() } }
    }
}

/** An opened post, the list it was opened from (used for swiping) and how to load more of that list. */
data class Open(
    val post: Post,
    val list: List<Post>,
    val more: () -> Unit,
    /** Where this page is scrolled to. Kept here so Back returns to the same spot. */
    val grid: LazyStaggeredGridState = LazyStaggeredGridState(),
)

/** A running slideshow: the list it plays through, where it started and how to load more. */
data class Slide(val list: List<Post>, val start: Int, val more: () -> Unit)

/** A page opened on top of the three tabs. */
private enum class Page { Saved, Theme, Downloads, Settings, Recommendations, Tags, Login, Backup }

@Composable
fun App() {
    val vm: FeedViewModel = viewModel()
    val tagsVm: TagsViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val history = remember { HistoryStore(ctx.applicationContext) }
    var tab by remember { mutableIntStateOf(0) }                 // 0 Home, 1 Search, 2 Account
    var homeTop by remember { mutableIntStateOf(0) }             // +1 each time Home is tapped while on Home
    var page by remember { mutableStateOf<Page?>(null) }
    val stack = remember { mutableStateListOf<Open>() }          // last = on screen
    val feeds = remember { mutableMapOf<Long, RelatedFeed>() }
    var sheet by remember { mutableStateOf<Post?>(null) }        // post whose 3-dot menu is open
    var slide by remember { mutableStateOf<Slide?>(null) }       // running slideshow

    val storageQuestion = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        GalleryPermission.answered(it)
    }
    DisposableEffect(Unit) {
        GalleryPermission.ask = { storageQuestion.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
        onDispose { GalleryPermission.ask = null }
    }

    LaunchedEffect(stack.isEmpty()) { if (stack.isEmpty()) feeds.clear() }
    LaunchedEffect(Unit) { Interests.loadExplore() }
    LaunchedEffect(Session.loggedIn, AppSettings.learn) { Interests.rebuild() }

    val homeState = rememberLazyStaggeredGridState()          // lives here so Home keeps its place when you visit other tabs
    var barsVisible by remember { mutableStateOf(true) }      // top bar + bottom buttons
    val homeAtTop by remember {
        derivedStateOf { homeState.firstVisibleItemIndex == 0 && homeState.firstVisibleItemScrollOffset == 0 }
    }
    var lastVersion by remember { mutableIntStateOf(vm.feedVersion) }
    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(vm.feedVersion) {                          // a new search / For You starts at the top
        if (vm.feedVersion != lastVersion) { lastVersion = vm.feedVersion; barsVisible = true; homeState.scrollToItem(0) }
    }
    LaunchedEffect(homeTop) {                                 // Home tapped (or Back) while on Home
        if (homeTop > 0) { barsVisible = true; homeState.animateScrollToItem(0) }
    }
    LaunchedEffect(tab) { barsVisible = true }

    // changing which ratings are shown reloads the home feed
    var lastRatings by remember { mutableStateOf(AppSettings.ratings) }
    LaunchedEffect(AppSettings.ratings) {
        if (AppSettings.ratings != lastRatings) { lastRatings = AppSettings.ratings; vm.refresh() }
    }

    // changing the For You sources reloads that feed with the new profile
    val sources = Triple(AppSettings.useSaved, AppSettings.useFavorites, AppSettings.useSearch)
    var lastSources by remember { mutableStateOf(sources) }
    LaunchedEffect(sources) {
        if (sources != lastSources) {
            lastSources = sources
            Interests.rebuild(force = true)
            if (vm.forYou) vm.refresh()
        }
    }

    // a selection belongs to the screen and feed it was made on
    LaunchedEffect(tab, page, stack.lastOrNull()?.post?.id, vm.feedVersion) { Selection.clear() }

    LaunchedEffect(slide != null) { Playback.covered = slide != null }   // pause a video behind the slideshow

    Box(Modifier.fillMaxSize().background(AppBackground)) {
        // lowest priority: screens drawn on top have their own Back handling
        BackHandler {
            when {
                tab != 0 -> tab = 0            // Search / Account -> Home
                !homeAtTop -> homeTop++        // Home, scrolled down -> back to the top
                vm.forYou || vm.tags.isNotEmpty() -> vm.search("", learn = false)   // a tag, search or For You -> All
                else -> confirmExit = true     // Home, at the top -> ask before closing
            }
        }
        if (confirmExit) {
            AlertDialog(
                onDismissRequest = { confirmExit = false },
                title = { Text("Close Danbooru?") },
                confirmButton = { TextButton(onClick = { confirmExit = false; ctx.findActivity()?.finish() }) { Text("Close") } },
                dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Stay") } },
            )
        }
        when (tab) {
            0 -> HomeScreen(
                vm, homeState, barsVisible, { barsVisible = it },
                onOpen = { stack.add(Open(it, vm.posts, vm::loadMore)) }, onMore = { sheet = it },
                onSeeAllTags = { page = Page.Tags },
            )
            1 -> SearchScreen(history, onSearch = { vm.search(it); tab = 0 })
            else -> AccountScreen(
                onLogin = { page = Page.Login },
                onSaved = { page = Page.Saved },
                onFavorites = {
                    Session.name?.let { vm.search("ordfav:${it.replace(' ', '_')}"); tab = 0 }
                },
                onDownloading = { page = Page.Downloads },
                onTheme = { page = Page.Theme },
                onSettings = { page = Page.Settings },
                onBackup = { page = Page.Backup },
            )
        }
        // the bottom buttons hide and show together with the home top bar (and make way for the selection bar)
        AnimatedVisibility(
            visible = (tab != 0 || barsVisible) && !Selection.active,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            BottomNav(tab, onSelect = { i -> if (i == 0 && tab == 0) homeTop++ else tab = i })
        }

        when (page) {
            Page.Saved -> {
                BackHandler { page = null }
                SavedScreen(
                    onBack = { page = null },
                    onOpen = { stack.add(Open(it, Library.posts, {})) },
                    onMore = { sheet = it },
                )
            }
            Page.Theme -> {
                BackHandler { page = null }
                ThemeScreen(onBack = { page = null })
            }
            Page.Backup -> {
                BackHandler { page = null }
                BackupScreen(onBack = { page = null })
            }
            Page.Downloads -> {
                BackHandler { page = null }
                DownloadsScreen(onBack = { page = null })
            }
            Page.Settings -> {
                BackHandler { page = null }
                SettingsScreen(history, onBack = { page = null }, onRecommendations = { page = Page.Recommendations })
            }
            Page.Recommendations -> {
                BackHandler { page = Page.Settings }
                RecommendationsScreen(onBack = { page = Page.Settings })
            }
            Page.Tags -> {
                BackHandler { page = null }
                TagsScreen(
                    tagsVm,
                    onBack = { page = null },
                    onSearch = { vm.search(it); stack.clear(); page = null; tab = 0 },
                )
            }
            Page.Login -> LoginScreen(onDone = { page = null }, onClose = { page = null })
            null -> {}
        }

        stack.lastOrNull()?.let { cur ->
            val post = cur.post
            val feed = feeds.getOrPut(post.id) { RelatedFeed(post, scope) }
            BackHandler { stack.removeAt(stack.lastIndex) }
            DetailScreen(
                post = post,
                feed = feed,
                gridState = cur.grid,
                onBack = { stack.removeAt(stack.lastIndex) },
                onOpenPost = { stack.add(Open(it, feed.posts, feed::loadMore)) },
                onMore = { sheet = it },
                onSwipe = { dir ->
                    val i = cur.list.indexOfFirst { it.id == post.id }
                    if (i >= 0 && i >= cur.list.size - 6) cur.more()
                    val j = i + dir
                    if (i >= 0 && j in cur.list.indices) {
                        stack[stack.lastIndex] = Open(cur.list[j], cur.list, cur.more)
                        true
                    } else false
                },
            )
        }

        if (Selection.active) {
            // added when selecting starts, so Back reaches it before the screen underneath
            BackHandler { Selection.clear() }
            SelectionBar(
                onSlideshow = { slide = Slide(Selection.posts.toList(), 0, {}) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        sheet?.let { p ->
            PostSheet(
                post = p,
                onTag = { vm.search(it); stack.clear(); page = null; tab = 0 },
                onSlideshow = {
                    // play through the list this post belongs to (feed, related, or saved)
                    val sources = buildList<Pair<List<Post>, () -> Unit>> {
                        stack.lastOrNull()?.let { o ->
                            add(o.list to o.more)
                            feeds[o.post.id]?.let { f -> add(f.posts to f::loadMore) }
                        }
                        add(vm.posts to vm::loadMore)
                        add(Library.posts to {})
                    }
                    val src = sources.firstOrNull { s -> s.first.any { it.id == p.id } }
                    slide = if (src != null) Slide(src.first, src.first.indexOfFirst { it.id == p.id }, src.second)
                    else Slide(listOf(p), 0, {})
                },
                onDismiss = { sheet = null },
            )
        }

        slide?.let { s -> SlideshowScreen(s.list, s.start, s.more, onClose = { slide = null }) }

        NoticePopup(Modifier.align(Alignment.TopCenter))   // last, so it shows above every screen
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
