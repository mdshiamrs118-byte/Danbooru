package com.example.danbooru

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.danbooru.ui.AccountScreen
import com.example.danbooru.ui.BottomNav
import com.example.danbooru.ui.DetailScreen
import com.example.danbooru.ui.HomeScreen
import com.example.danbooru.ui.LoginScreen
import com.example.danbooru.ui.PinTheme
import com.example.danbooru.ui.PostSheet
import com.example.danbooru.ui.RecommendationsScreen
import com.example.danbooru.ui.SavedScreen
import com.example.danbooru.ui.SearchScreen
import com.example.danbooru.ui.SettingsScreen
import com.example.danbooru.ui.SlideshowScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        Interests.init(this)
        Session.init(this)
        Library.init(this)
        val light = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
        setContent { PinTheme { App() } }
    }
}

/** An opened post, the list it was opened from (used for swiping) and how to load more of that list. */
data class Open(val post: Post, val list: List<Post>, val more: () -> Unit)

/** A running slideshow: the list it plays through, where it started and how to load more. */
data class Slide(val list: List<Post>, val start: Int, val more: () -> Unit)

@Composable
fun App() {
    val vm: FeedViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val history = remember { HistoryStore(ctx.applicationContext) }
    var tab by remember { mutableIntStateOf(0) }                 // 0 Home, 1 Search, 2 Account
    var homeTop by remember { mutableIntStateOf(0) }             // +1 each time Home is tapped while on Home
    var page by remember { mutableStateOf<String?>(null) }       // "saved" | "login" | "settings" overlay
    val stack = remember { mutableStateListOf<Open>() }          // last = on screen
    val feeds = remember { mutableMapOf<Long, RelatedFeed>() }
    var sheet by remember { mutableStateOf<Post?>(null) }        // post whose 3-dot menu is open
    var slide by remember { mutableStateOf<Slide?>(null) }       // running slideshow

    LaunchedEffect(stack.isEmpty()) { if (stack.isEmpty()) feeds.clear() }
    LaunchedEffect(Unit) { Interests.loadExplore() }

    // changing which ratings are shown reloads the home feed
    var lastRatings by remember { mutableStateOf(AppSettings.ratings) }
    LaunchedEffect(AppSettings.ratings) {
        if (AppSettings.ratings != lastRatings) { lastRatings = AppSettings.ratings; vm.refresh() }
    }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        when (tab) {
            0 -> HomeScreen(vm, scrollTop = homeTop, onOpen = { stack.add(Open(it, vm.posts, vm::loadMore)) }, onMore = { sheet = it })
            1 -> SearchScreen(history, onSearch = { vm.search(it); tab = 0 })
            else -> AccountScreen(
                onLogin = { page = "login" },
                onSaved = { page = "saved" },
                onFavorites = {
                    Session.name?.let { vm.search("ordfav:${it.replace(' ', '_')}"); tab = 0 }
                },
                onSettings = { page = "settings" },
            )
        }
        BottomNav(tab, onSelect = { i -> if (i == 0 && tab == 0) homeTop++ else tab = i }, modifier = Modifier.align(Alignment.BottomCenter))

        when (page) {
            "saved" -> {
                BackHandler { page = null }
                SavedScreen(
                    onBack = { page = null },
                    onOpen = { stack.add(Open(it, Library.posts, {})) },
                    onMore = { sheet = it },
                )
            }
            "settings" -> {
                BackHandler { page = null }
                SettingsScreen(history, onBack = { page = null }, onRecommendations = { page = "reco" })
            }
            "reco" -> {
                BackHandler { page = "settings" }
                RecommendationsScreen(onBack = { page = "settings" })
            }
            "login" -> LoginScreen(onDone = { page = null }, onClose = { page = null })
        }

        stack.lastOrNull()?.let { cur ->
            val post = cur.post
            val feed = feeds.getOrPut(post.id) { RelatedFeed(post, scope) }
            BackHandler { stack.removeAt(stack.lastIndex) }
            DetailScreen(
                post = post,
                feed = feed,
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
    }
}
