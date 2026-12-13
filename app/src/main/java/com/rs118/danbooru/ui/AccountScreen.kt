package com.rs118.danbooru.ui

import com.rs118.danbooru.mediaCount
import com.rs118.danbooru.withRatings
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Collections
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import com.rs118.danbooru.Session
import com.rs118.danbooru.gridUrl
import com.rs118.danbooru.str
import com.rs118.danbooru.usable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val infoKeys = listOf(
    "id" to "User ID",
    "created_at" to "Join date",
    "last_logged_in_at" to "Last login",
    "post_upload_count" to "Posts",
    "post_update_count" to "Post changes",
    "note_update_count" to "Note changes",
    "favorite_count" to "Favorites",
    "wiki_page_version_count" to "Wiki page changes",
    "artist_version_count" to "Artist changes",
    "pool_version_count" to "Pool changes",
    "forum_post_count" to "Forum posts",
    "comment_count" to "Comments",
    "positive_feedback_count" to "Positive feedback",
    "neutral_feedback_count" to "Neutral feedback",
    "negative_feedback_count" to "Negative feedback",
    "per_page" to "Posts per page",
    "time_zone" to "Time zone",
)

@Composable
fun AccountScreen(
    onLogin: () -> Unit, onSaved: () -> Unit, onCollections: () -> Unit, onFollowing: () -> Unit, onFolder: (String) -> Unit, onFavorites: () -> Unit, onDownloading: () -> Unit, onTheme: () -> Unit,
    onSettings: () -> Unit, onBackup: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var favPosts by remember { mutableStateOf<List<Post>>(emptyList()) }
    val p = Session.profile

    // a few favorites for the preview card
    LaunchedEffect(Session.loggedIn, Session.name, AppSettings.ratings) {
        val name = Session.name
        favPosts = if (Session.loggedIn && name != null) {
            try {
                DanbooruApi.posts(withRatings("ordfav:${name.replace(' ', '_')}", AppSettings.ratings), 1, 6).filter { it.usable }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
        } else emptyList()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(
                "Your account", Modifier.fillMaxWidth().padding(vertical = 8.dp),
                textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.Medium,
            )
        }

        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(PinGray).padding(16.dp)
        ) {
            if (Session.loggedIn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF0A84D0)), Alignment.Center) {
                        Text((Session.name ?: "?").take(1).uppercase(), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(Session.name ?: "", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(Session.level, color = Muted)
                    }
                }
            } else {
                Text("You're not logged in", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Log in or sign up to search with more tags and favorite posts.",
                    Modifier.padding(top = 4.dp, bottom = 12.dp), color = Muted,
                )
                Button(
                    onClick = onLogin,
                    colors = ButtonDefaults.buttonColors(containerColor = PinRed),
                    shape = RoundedCornerShape(24.dp),
                ) { Text("Log in / Sign up", fontWeight = FontWeight.Bold) }
            }
        }

        SectionHeader("Library")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BoardCard(
                "Saved", mediaCount(Library.posts), Library.posts.filter { AppSettings.allows(it.rating) }.take(3), onSaved, Modifier.weight(1f),
            )
            BoardCard(
                "Favorites",
                if (Session.loggedIn) (p?.str("favorite_count")?.let { "$it posts" } ?: "Your favorites") else "Log in to see",
                favPosts.filter { AppSettings.allows(it.rating) },
                { if (Session.loggedIn) onFavorites() else onLogin() },
                Modifier.weight(1f),
            )
        }

        if (Collections.folders.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Collections.folders.take(2).forEach { f ->
                    BoardCard(
                        f.name, "${f.posts.size} post${if (f.posts.size == 1) "" else "s"}",
                        f.posts.filter { AppSettings.allows(it.rating) }.take(3), { onFolder(f.name) }, Modifier.weight(1f),
                    )
                }
                if (Collections.folders.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        FollowingRow(onFollowing)
        CollectionsRow(onCollections)
        DownloadingRow(onDownloading)
        ThemeRow(onTheme)
        BackupRow(onBackup)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(RoundedCornerShape(20.dp))
                .background(PinGray).clickable(onClick = onSettings).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Settings, null)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Settings", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Browsing, downloads, slideshow, Tasker and more", fontSize = 13.sp, color = Muted)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }

        if (Session.loggedIn && p != null) {
            SectionHeader("Account info")
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
                Text("Level", Modifier.weight(0.45f), fontWeight = FontWeight.Bold)
                Text(Session.level, Modifier.weight(0.55f))
            }
            infoKeys.forEach { (key, label) ->
                var v = p.str(key) ?: return@forEach
                if (key == "created_at" || key == "last_logged_in_at") v = v.take(10)
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
                    Text(label, Modifier.weight(0.45f), fontWeight = FontWeight.Bold)
                    Text(v, Modifier.weight(0.55f))
                }
            }
            SectionHeader("Account")
            MenuRow(if (refreshing) "Refreshing…" else "Refresh info") {
                if (!refreshing) scope.launch {
                    refreshing = true
                    val np = DanbooruApi.profile(Session.cookie)
                    if (np != null) Session.updateProfile(np) else Library.toast("Session expired. Log in again.")
                    refreshing = false
                }
            }
            MenuRow("Log out") { Session.logout() }
        }
    }
}

/** Pinterest-style board card: one big preview, two small ones, then a title and count. */
@Composable
internal fun BoardCard(title: String, subtitle: String, posts: List<Post>, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp)).background(PinGray)) {
            Thumb(posts.getOrNull(0), Modifier.weight(2f).fillMaxHeight())
            Spacer(Modifier.width(2.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Thumb(posts.getOrNull(1), Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                Thumb(posts.getOrNull(2), Modifier.weight(1f).fillMaxWidth())
            }
        }
        Text(title, Modifier.padding(start = 4.dp, top = 6.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, Modifier.padding(start = 4.dp), fontSize = 13.sp, color = Muted)
    }
}

@Composable
private fun Thumb(p: Post?, modifier: Modifier) {
    if (p != null) {
        AsyncImage(
            model = Library.picture(p, p.gridUrl),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier.background(PinGray))
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 18.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}
