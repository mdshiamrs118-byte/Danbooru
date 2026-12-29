package com.rs118.danbooru

import com.rs118.danbooru.ui.FeedPageScreen
import com.rs118.danbooru.ui.FeedKind
import androidx.compose.runtime.key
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
import android.content.Intent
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
import com.rs118.danbooru.ui.RadialMenuOverlay
import com.rs118.danbooru.ui.PostSheet
import com.rs118.danbooru.ui.RecommendationsScreen
import com.rs118.danbooru.ui.SavedScreen
import com.rs118.danbooru.ui.CollectionsScreen
import com.rs118.danbooru.ui.FollowingScreen
import com.rs118.danbooru.ui.SimilarScreen
import com.rs118.danbooru.ui.AboutScreen
import com.rs118.danbooru.ui.CloudScreen
import com.rs118.danbooru.ui.CollectionScreen
import com.rs118.danbooru.ui.CollectionPicker
import com.rs118.danbooru.ui.SearchScreen
import com.rs118.danbooru.ui.SelectionBar
import com.rs118.danbooru.ui.SettingsScreen
import com.rs118.danbooru.ui.SlideshowScreen
import com.rs118.danbooru.ui.TagsScreen

/** A post another app (Tasker) asked to open. [seq] changes every time so the same post can be asked for twice. */
object Launch {
    var request by mutableStateOf<Pair<Long, Int>?>(null)
    private var seq = 0
    fun open(id: Long) { if (id > 0) request = id to ++seq }
}

class MainActivity : ComponentActivity() {
    private fun handle(i: Intent?) {
        val id = i?.getLongExtra("open_post", 0L) ?: 0L
        i?.removeExtra("open_post")
        // only while the Tasker plug-in is switched on in Settings
        if (id > 0 && AppSettings.tasker) Launch.open(id)
        // tapped the daily top post notification
        val daily = i?.getLongExtra("open_daily", 0L) ?: 0L
        i?.removeExtra("open_daily")
        if (daily > 0) Launch.open(daily)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        Themes.init(this)
        Interests.init(this)
        Blocklist.init(this)
        Session.init(this)
        Library.init(this)
        Favorites.init(this)
        Collections.init(this)
        Following.init(this)
        DailyPost.ensureScheduled(this)
        Cloud.init(this)
        Updater.init(this)
        if (Cloud.pending > 0) Cloud.kick()
        val light = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
        if (savedInstanceState == null) handle(intent)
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
private enum class Page { Cloud, About, Saved, Collections, Following, Theme, Downloads, Settings, Recommendations, Tags, Login, Backup }

/**
 * What is on screen above the tabs, bottom to top. Back removes the last one, so it always returns to
 * where you came from (an image, the tag list, the account tab...).
 */
private sealed interface Nav {
    /** An opened post. Swiping to the next post replaces [at]. */
    class Detail(first: Open) : Nav {
        var at by mutableStateOf(first)
    }

    /** For You, the favorites or a tag search, each with its own posts and its own place in the list. */
    class Feed(val vm: FeedViewModel, val kind: FeedKind) : Nav {
        val grid = LazyStaggeredGridState()
    }

    class Screen(val page: Page) : Nav

    /** One collection's posts. */
    class Folder(val name: String) : Nav

    /** Posts that look like one post. */
    class Similar(val post: Post) : Nav
}

@Composable
fun App() {
    val vm: FeedViewModel = viewModel()            // the home page: all posts
    val tagsVm: TagsViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val history = remember { HistoryStore(ctx.applicationContext) }
    var tab by remember { mutableIntStateOf(0) }                 // 0 Home, 1 Search, 2 Account
    var homeTop by remember { mutableIntStateOf(0) }             // +1 each time Home is tapped while on Home
    val nav = remember { mutableStateListOf<Nav>() }             // last = on screen
    val feeds = remember { mutableMapOf<Long, RelatedFeed>() }
    var sheet by remember { mutableStateOf<Post?>(null) }        // post whose 3-dot menu is open
    var slide by remember { mutableStateOf<Slide?>(null) }       // running slideshow

    fun push(page: Page) { nav.add(Nav.Screen(page)) }
    fun openPost(o: Open) { nav.add(Nav.Detail(o)) }
    fun openSimilar(p: Post) { nav.add(Nav.Similar(p)) }
    fun openForYou() { nav.add(Nav.Feed(FeedViewModel("", true), FeedKind.ForYou)) }
    fun openFavorites() {
        val name = Session.name ?: return
        nav.add(Nav.Feed(FeedViewModel("ordfav:${name.replace(' ', '_')}", false), FeedKind.Favorites))
    }
    /** [learn] = false for taps on the top-bar tags (they come from what is learned already). */
    fun openSearch(query: String, learn: Boolean = true) {
        val clean = asPostQuery(query)
        if (clean.isEmpty()) return
        if (learn) Interests.noteSearch(clean)
        nav.add(Nav.Feed(FeedViewModel(clean, false), FeedKind.Search))
    }

    val storageQuestion = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        GalleryPermission.answered(it)
    }
    DisposableEffect(Unit) {
        GalleryPermission.ask = { storageQuestion.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
        onDispose { GalleryPermission.ask = null }
    }

    // a post another app asked for: look it up and open it
    LaunchedEffect(Launch.request) {
        val (id, _) = Launch.request ?: return@LaunchedEffect      // (the request is not cleared here: that would restart this block)
        var failure: String? = null
        val post = nav.firstNotNullOfOrNull { (it as? Nav.Detail)?.at?.post?.takeIf { p -> p.id == id } }
            ?: try {
                DanbooruApi.posts("id:$id", 1, 1).firstOrNull()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message; null
            }
        if (post == null) {
            Library.toast(if (failure != null) "Couldn't open post $id: $failure" else "Post $id not found")
            return@LaunchedEffect
        }
        openPost(Open(post, listOf(post), {}))
    }

    val noDetail = nav.none { it is Nav.Detail }
    LaunchedEffect(noDetail) { if (noDetail) feeds.clear() }
    LaunchedEffect(Unit) { Interests.loadExplore() }
    LaunchedEffect(Session.loggedIn, AppSettings.learn) { Interests.rebuild() }

    val homeState = rememberLazyStaggeredGridState()          // lives here so Home keeps its place when you visit other tabs
    var barsVisible by remember { mutableStateOf(true) }      // top bar + bottom buttons
    val homeAtTop by remember {
        derivedStateOf { homeState.firstVisibleItemIndex == 0 && homeState.firstVisibleItemScrollOffset == 0 }
    }
    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(homeTop) {                                 // Home tapped (or Back) while on Home
        if (homeTop > 0) { barsVisible = true; homeState.animateScrollToItem(0) }
    }
    LaunchedEffect(tab) { barsVisible = true }

    // changing which ratings are shown reloads every feed
    var lastRatings by remember { mutableStateOf(AppSettings.ratings) }
    LaunchedEffect(AppSettings.ratings) {
        if (AppSettings.ratings != lastRatings) {
            lastRatings = AppSettings.ratings
            vm.refresh()
            nav.filterIsInstance<Nav.Feed>().forEach { it.vm.refresh() }
        }
    }

    // changing the For You sources reloads that feed with the new profile
    val sources = Triple(AppSettings.useSaved, AppSettings.useFavorites, AppSettings.useSearch)
    var lastSources by remember { mutableStateOf(sources) }
    LaunchedEffect(sources) {
        if (sources != lastSources) {
            lastSources = sources
            Interests.rebuild(force = true)
            nav.filterIsInstance<Nav.Feed>().filter { it.vm.forYou }.forEach { it.vm.refresh() }
        }
    }

    // a selection belongs to the screen it was made on
    LaunchedEffect(tab, nav.size, (nav.lastOrNull() as? Nav.Detail)?.at?.post?.id) { Selection.clear() }

    LaunchedEffect(slide != null) { Playback.covered = slide != null }   // pause a video behind the slideshow

    Box(Modifier.fillMaxSize().background(AppBackground)) {
        // lowest priority: screens drawn on top have their own Back handling
        BackHandler {
            when {
                nav.isNotEmpty() -> nav.removeAt(nav.lastIndex)   // back to where you came from
                tab != 0 -> tab = 0                               // Search / Account -> Home
                !homeAtTop -> homeTop++                           // Home, scrolled down -> back to the top
                else -> confirmExit = true                        // Home, at the top -> ask before closing
            }
        }
        androidx.compose.runtime.LaunchedEffect(Unit) { Updater.checkIfDue() }
        Updater.available?.takeIf { Updater.showDialog }?.let { r ->
            AlertDialog(
                onDismissRequest = { Updater.showDialog = false },
                title = { Text("Version ${r.version} is available") },
                text = { Text("You have ${Updater.installed}." + if (r.notes.isNotBlank()) "\n\n" + r.notes.take(400) else "") },
                confirmButton = { TextButton(onClick = { Updater.showDialog = false; Actions.openUrl(ctx, r.apkUrl ?: r.pageUrl) }) { Text("Download") } },
                dismissButton = { TextButton(onClick = { Updater.showDialog = false }) { Text("Later") } },
            )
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
                onOpen = { openPost(Open(it, vm.posts, vm::loadMore)) }, onMore = { sheet = it },
                onSeeAllTags = { push(Page.Tags) },
                onForYou = { openForYou() },
                onTag = { openSearch(it, learn = false) },
            )
            1 -> SearchScreen(history, onSearch = { openSearch(it) })
            else -> AccountScreen(
                onLogin = { push(Page.Login) },
                onSaved = { push(Page.Saved) },
                onCollections = { push(Page.Collections) },
                onFollowing = { push(Page.Following) },
                onFolder = { nav.add(Nav.Folder(it)) },
                onFavorites = { openFavorites() },
                onDownloading = { push(Page.Downloads) },
                onTheme = { push(Page.Theme) },
                onSettings = { push(Page.Settings) },
                onBackup = { push(Page.Backup) },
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

        nav.forEachIndexed { index, n ->
            key(n) {
                when (n) {
                    is Nav.Screen -> when (n.page) {
                        Page.Saved -> SavedScreen(
                            onBack = { nav.remove(n) },
                            onOpen = { list, p -> openPost(Open(p, list, {})) },
                            onMore = { sheet = it },
                        )
                        Page.Collections -> CollectionsScreen(
                            onBack = { nav.remove(n) },
                            onOpenFolder = { nav.add(Nav.Folder(it)) },
                        )
                        Page.Following -> FollowingScreen(
                            onBack = { nav.remove(n) },
                            onOpen = { list, p -> openPost(Open(p, list, {})) },
                            onMore = { sheet = it },
                            onArtist = { openSearch(it, learn = false) },
                        )
                        Page.About -> AboutScreen(onBack = { nav.remove(n) })
                        Page.Cloud -> CloudScreen(onBack = { nav.remove(n) })
                        Page.Theme -> ThemeScreen(onBack = { nav.remove(n) })
                        Page.Backup -> BackupScreen(onBack = { nav.remove(n) })
                        Page.Downloads -> DownloadsScreen(onBack = { nav.remove(n) })
                        Page.Settings -> SettingsScreen(history, onBack = { nav.remove(n) }, onRecommendations = { push(Page.Recommendations) }, onAbout = { push(Page.About) }, onCloud = { push(Page.Cloud) })
                        Page.Recommendations -> RecommendationsScreen(onBack = { nav.remove(n) })
                        Page.Tags -> TagsScreen(
                            tagsVm,
                            onBack = { nav.remove(n) },
                            onSearch = { openSearch(it) },
                        )
                        Page.Login -> LoginScreen(onDone = { nav.remove(n) }, onClose = { nav.remove(n) })
                    }
                    is Nav.Similar -> SimilarScreen(
                        post = n.post,
                        onBack = { nav.remove(n) },
                        onOpen = { list, p -> openPost(Open(p, list, {})) },
                        onMore = { sheet = it },
                    )
                    is Nav.Folder -> CollectionScreen(
                        name = n.name,
                        onBack = { nav.remove(n) },
                        onOpen = { list, p -> openPost(Open(p, list, {})) },
                        onMore = { sheet = it },
                    )
                    is Nav.Feed -> {
                        DisposableEffect(n) { onDispose { n.vm.close() } }
                        FeedPageScreen(
                            vm = n.vm,
                            kind = n.kind,
                            grid = n.grid,
                            onBack = { nav.remove(n) },
                            onOpen = { openPost(Open(it, com.rs118.danbooru.ui.PageViews.sorted(com.rs118.danbooru.ui.feedViewKey(n.vm), n.vm.posts), n.vm::loadMore)) },
                            onMore = { sheet = it },
                        )
                    }
                    is Nav.Detail -> if (index == nav.lastIndex) {
                        // only the one on top is drawn (a video underneath must not keep playing)
                        val cur = n.at
                        val post = cur.post
                        val feed = feeds.getOrPut(post.id) { RelatedFeed(post, scope) }
                        DetailScreen(
                            post = post,
                            feed = feed,
                            gridState = cur.grid,
                            onBack = { nav.remove(n) },
                            onOpenPost = { openPost(Open(it, feed.posts, feed::loadMore)) },
                            onMore = { sheet = it },
                            onSearchTag = { openSearch(it) },
                            onSwipe = { dir ->
                                val i = cur.list.indexOfFirst { it.id == post.id }
                                if (i >= 0 && i >= cur.list.size - 6) cur.more()
                                val j = i + dir
                                if (i >= 0 && j in cur.list.indices) {
                                    n.at = Open(cur.list[j], cur.list, cur.more)
                                    true
                                } else false
                            },
                        )
                    }
                }
            }
        }

        if (Selection.active) {
            // added when selecting starts, so Back reaches it before the screen underneath
            BackHandler { Selection.clear() }
            SelectionBar(
                onSlideshow = { slide = Slide(Selection.posts.toList(), 0, {}) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

    // play through the list this post belongs to (a feed, related posts, or saved)
    fun startSlideshow(p: Post) {
        val sources = buildList<Pair<List<Post>, () -> Unit>> {
            nav.asReversed().forEach { n ->
                when (n) {
                    is Nav.Detail -> {
                        add(n.at.list to n.at.more)
                        feeds[n.at.post.id]?.let { f -> add(f.posts to f::loadMore) }
                    }
                    is Nav.Feed -> add(com.rs118.danbooru.ui.PageViews.sorted(com.rs118.danbooru.ui.feedViewKey(n.vm), n.vm.posts) to n.vm::loadMore)
                    is Nav.Folder -> add(com.rs118.danbooru.ui.PageViews.sorted("folder:${n.name}", Collections.find(n.name)?.posts.orEmpty()) to {})
                    is Nav.Similar -> {}
                    is Nav.Screen -> {}
                }
            }
            add(vm.posts to vm::loadMore)
            add(com.rs118.danbooru.ui.PageViews.sorted("saved", Library.posts) to {})
        }
        val src = sources.firstOrNull { s -> s.first.any { it.id == p.id } }
        slide = if (src != null) Slide(src.first, src.first.indexOfFirst { it.id == p.id }, src.second)
        else Slide(listOf(p), 0, {})
                    }

        sheet?.let { p ->
            PostSheet(
                post = p,
                onTag = { openSearch(it) },
                onSlideshow = { startSlideshow(p) },
                onSimilar = { openSimilar(p) },
                onDismiss = { sheet = null },
            )
        }

        CollectionPicker()
        RadialMenuOverlay(onSlideshow = { startSlideshow(it) }, onSearch = { openSearch(it) }, onSimilar = { openSimilar(it) })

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
