package com.rs118.danbooru.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Following
import com.rs118.danbooru.Post
import com.rs118.danbooru.Themes

/** The row on the Account page. */
@Composable
fun FollowingRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.PersonAdd, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Following", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            val n = Following.artists.size
            val fresh = Following.newCount()
            Text(
                when {
                    n == 0 -> "Follow artists to see their new posts"
                    fresh > 0 -> "$n artists, $fresh new"
                    else -> "$n artist${if (n == 1) "" else "s"}"
                },
                fontSize = 13.sp, color = Muted,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

/** New posts from the artists you follow. */
@Composable
fun FollowingScreen(
    onBack: () -> Unit,
    onOpen: (List<Post>, Post) -> Unit,
    onMore: (Post) -> Unit,
    onArtist: (String) -> Unit,
) {
    var manage by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(Following.artists.size) { Following.refresh() }
    val fresh = Following.allNew()
    val posts = if (showAll || fresh.isEmpty()) Following.allLatest() else fresh
    val view = rememberViewOptions()
    val entries = view.rememberEntries(posts)
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Following", onBack) {
            if (Following.loading) CircularProgressIndicator(Modifier.padding(end = 8.dp).size(20.dp), strokeWidth = 2.dp)
            TextButton(onClick = { manage = true }, enabled = Following.artists.isNotEmpty()) { Text("Manage") }
        }
        if (Following.artists.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text(
                    "You aren't following anyone yet.\nOpen a post's menu (or hold an image) and choose Follow artist.",
                    textAlign = TextAlign.Center, color = Muted,
                )
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Following.artists.toList(), key = { it }) { a ->
                    val n = Following.newOf(a).size
                    Row(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                            .clickable { Following.markSeen(a); onArtist(a) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(a.replace('_', ' '), fontSize = 15.sp, maxLines = 1)
                        if (n > 0) Text("  $n new", fontSize = 13.sp, color = PinRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        fresh.isEmpty() -> "Nothing new. Showing the latest."
                        showAll -> "Latest from your artists"
                        else -> "${fresh.size} new"
                    },
                    Modifier.weight(1f), color = Muted, fontSize = 14.sp,
                )
                if (fresh.isNotEmpty()) TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Only new" else "Show all") }
                if (fresh.isNotEmpty()) TextButton(onClick = { Following.markAllSeen() }) { Text("Mark all seen") }
            }
            ViewBar(view, posts)
            if (Following.failed && posts.isEmpty()) {
                Text("Couldn't load some artists. Check your connection and reopen this page.", Modifier.padding(16.dp), color = Muted)
            }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(AppSettings.columns),
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(Themes.current.gap.dp),
                verticalItemSpacing = Themes.current.gap.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                viewItems(entries) { p -> PinCard(p, { onOpen(view.posts(posts), it) }, onMore) }
            }
        }
    }
    if (manage) AlertDialog(
        onDismissRequest = { manage = false },
        title = { Text("Following") },
        text = {
            LazyColumn {
                items(Following.artists.toList(), key = { it }) { a ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.replace('_', ' '), Modifier.weight(1f), fontSize = 16.sp, maxLines = 1)
                        TextButton(onClick = { Following.unfollow(a) }) { Text("Unfollow") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { manage = false }) { Text("Done") } },
    )
}
