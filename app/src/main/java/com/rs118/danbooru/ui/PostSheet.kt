package com.rs118.danbooru.ui

import com.rs118.danbooru.isVideo
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.runtime.LaunchedEffect
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.Favorites
import com.rs118.danbooru.Session
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import com.rs118.danbooru.Collections
import com.rs118.danbooru.Following
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rs118.danbooru.Actions
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import com.rs118.danbooru.dateText
import com.rs118.danbooru.gridUrl
import com.rs118.danbooru.ratio
import com.rs118.danbooru.ratingName
import com.rs118.danbooru.sizeText
import com.rs118.danbooru.statusName
import com.rs118.danbooru.tagList
import com.rs118.danbooru.title

private data class TagGroup(val title: String, val tags: List<String>, val color: Color, val open: Boolean, val category: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostSheet(
    post: Post,
    onTag: (String) -> Unit,
    onSlideshow: () -> Unit,
    onSimilar: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    var tagsOpen by remember { mutableStateOf(false) }   // main Tags folder: collapsed by default
    var infoOpen by remember { mutableStateOf(false) }
    var talkOpen by remember { mutableStateOf(false) }
    var elseOpen by remember { mutableStateOf(false) }
    val groups = remember(post.id) {
        listOf(
            TagGroup("Artist", post.artist.tagList(), categoryColor(1), true, 1),
            TagGroup("Copyright", post.copyright.tagList(), categoryColor(3), true, 3),
            TagGroup("Character", post.character.tagList(), categoryColor(4), true, 4),
            TagGroup("General", post.general.tagList(), categoryColor(0), true, 0),
            TagGroup("Meta", post.meta.tagList(), categoryColor(5), false, 5),
        ).filter { it.tags.isNotEmpty() }
    }
    val total = groups.sumOf { it.tags.size }
    LaunchedEffect(post.id, Session.loggedIn) { Favorites.check(post.id) }
    LaunchedEffect(post.id) { Library.check(post.id) }   // the gallery copy may have been deleted

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(bottom = 16.dp)
        ) {
            Box(Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = post.gridUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.Center).height(200.dp).widthIn(max = 260.dp)
                        .aspectRatio(post.ratio, matchHeightConstraintsFirst = true)
                        .downloadRing(post.id, 16.dp)
                        .clip(RoundedCornerShape(16.dp)).background(PinGray),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart)) {
                    Icon(Icons.Filled.Close, "Close")
                }
            }
            Text(
                "${post.title} · #${post.id}",
                Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp)).clickable { Actions.copyId(ctx, post) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(10.dp))

            SheetRow(Icons.Outlined.PlayCircle, "Slideshow") { onSlideshow(); onDismiss() }
            val fav = Favorites.isFavorite(post.id)
            SheetRow(
                if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                if (fav) "Remove from favorites" else "Add to favorites",
                tint = if (fav) PinRed else Color.Unspecified,
            ) { Favorites.toggle(post) }
            SeeMoreRow(Interests.boostedTags(post.id)) {
                if (Interests.boostedTags(post.id) != null) Interests.undoSeeMore(post.id)
                else if (Interests.seeMore(post).isEmpty()) Library.toast("Nothing to learn from this post")
            }
            post.artist.tagList().firstOrNull()?.let { a ->
                val on = Following.isFollowing(a)
                SheetRow(if (on) Icons.Outlined.PersonRemove else Icons.Outlined.PersonAdd, (if (on) "Unfollow " else "Follow ") + a.replace('_', ' ')) { Following.toggle(a) }
            }
            val picture = (if (post.isVideo) post.gridUrl else post.largeUrl ?: post.fileUrl ?: post.gridUrl)
            if (picture != null) {
                FolderRow(Icons.Outlined.TravelExplore, "Search elsewhere", elseOpen) { elseOpen = !elseOpen }
                if (elseOpen) {
                    val enc = android.net.Uri.encode(picture)
                    listOf(
                        "SauceNAO" to "https://saucenao.com/search.php?url=$enc",
                        "Google Lens" to "https://lens.google.com/uploadbyurl?url=$enc",
                        "Yandex" to "https://yandex.com/images/search?rpt=imageview&url=$enc",
                        "TinEye" to "https://tineye.com/search?url=$enc",
                        "Ascii2D" to "https://ascii2d.net/search/url/$enc",
                        "IQDB" to "https://iqdb.org/?url=$enc",
                    ).forEach { (name, link) ->
                        Text(
                            name, Modifier.fillMaxWidth().clickable { Actions.openUrl(ctx, link) }.padding(start = 68.dp, top = 10.dp, bottom = 10.dp),
                            fontSize = 16.sp,
                        )
                    }
                }
            }
            SheetRow(Icons.Outlined.ImageSearch, "Find similar images") { onSimilar(); onDismiss() }
            SheetRow(Icons.Outlined.Folder, "Add to collection") { Collections.pickFor = listOf(post); onDismiss() }
            SheetRow(Icons.Outlined.Share, "Share") { Actions.share(ctx, post); onDismiss() }
            if (Library.posts.any { it.id == post.id }) {
                if (Library.isInGallery(post.id)) {
                    InfoRow(Icons.Filled.Check, "Already in gallery")
                } else {
                    SheetRow(Icons.Outlined.PhotoLibrary, "Save to gallery") { Library.saveToGallery(post); onDismiss() }
                }
                SheetRow(Icons.Outlined.Delete, "Remove from saved") { Library.delete(post); onDismiss() }
            } else {
                SheetRow(Icons.Outlined.Download, if (post.isVideo) "Download video" else "Download image") { Library.save(post); onDismiss() }
            }
            SheetRow(Icons.Outlined.Link, "Copy link") { Actions.copyLink(ctx, post); onDismiss() }
            SheetRow(Icons.Outlined.OpenInBrowser, "Open in browser") { Actions.openInBrowser(ctx, post); onDismiss() }

            FolderRow(Icons.Outlined.LocalOffer, "Tags ($total)", tagsOpen) { tagsOpen = !tagsOpen }
            if (tagsOpen) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp)) {
                    groups.forEach { g -> TagSection(g) { tag -> onTag(tag); onDismiss() } }
                }
            }

            FolderRow(Icons.Outlined.ChatBubbleOutline, "Comments and notes", talkOpen) { talkOpen = !talkOpen }
            if (talkOpen) CommentsSection(post.id)
            FolderRow(Icons.Outlined.Info, "Info", infoOpen) { infoOpen = !infoOpen }
            if (infoOpen) {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                    InfoLine("ID", "${post.id}") { Actions.copyId(ctx, post) }
                    if (post.uploaderId != 0L) InfoLine("Uploader ID", "${post.uploaderId}")
                    InfoLine("Date", post.dateText())
                    InfoLine("Size", post.sizeText())
                    if (post.source.isNotBlank()) {
                        InfoLine("Source", post.source, link = post.source.startsWith("http")) { Actions.openUrl(ctx, post.source) }
                    }
                    InfoLine("Rating", post.ratingName)
                    InfoLine("Score", "${post.score} (+${post.up} / -${post.down})")
                    InfoLine("Favorites", "${post.favCount}")
                    InfoLine("Status", post.statusName)
                }
            }
        }
    }
}

/** A menu line that only tells something; it can't be tapped. */
@Composable
private fun InfoRow(icon: ImageVector, label: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = Muted)
        Text(label, Modifier.padding(start = 20.dp), fontSize = 18.sp, color = Muted)
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, tint: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (tint == Color.Unspecified) LocalContentColor.current else tint)
        Text(label, Modifier.padding(start = 20.dp), fontSize = 18.sp)
    }
}

/** Highlighted while on; [tags] is null when off. */
@Composable
private fun SeeMoreRow(tags: List<String>?, onClick: () -> Unit) {
    val on = tags != null
    val background by animateColorAsState(if (on) PinRed.copy(alpha = 0.14f) else Color.Transparent, label = "seeMore")
    val iconScale by animateFloatAsState(
        if (on) 1.15f else 1f, spring(dampingRatio = Spring.DampingRatioHighBouncy), label = "thumb",
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).background(background)
            .toggleable(value = on, role = Role.Switch, onValueChange = { onClick() })
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (on) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, null,
            Modifier.size(24.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
            tint = if (on) PinRed else LocalContentColor.current,
        )
        Column(Modifier.padding(start = 20.dp).weight(1f)) {
            Text(
                "See more like this", fontSize = 18.sp,
                color = if (on) PinRed else Color.Unspecified,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            )
            if (tags != null) {
                Text(
                    tags.joinToString(", ") { it.replace('_', ' ') } + " · tap to undo",
                    fontSize = 12.sp, color = Muted,
                )
            }
        }
        if (on) Icon(Icons.Filled.Check, "On", Modifier.size(22.dp), tint = PinRed)
    }
}

@Composable
private fun FolderRow(icon: ImageVector, label: String, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp))
        Text(label, Modifier.padding(start = 20.dp).weight(1f), fontSize = 18.sp)
        Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Collapse" else "Expand")
    }
}

@Composable
private fun InfoLine(label: String, value: String, link: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("$label: ", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            value,
            fontSize = 15.sp,
            color = if (link) categoryColor(0) else Color.Unspecified,
            modifier = if (onClick != null) Modifier.weight(1f).clickable(onClick = onClick) else Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun TagSection(g: TagGroup, onTag: (String) -> Unit) {
    var open by remember { mutableStateOf(g.open) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${g.title} (${g.tags.size})", Modifier.weight(1f), color = g.color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Collapse" else "Expand")
        }
        if (open) {
            FlowRow(
                Modifier.padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                g.tags.forEach { tag ->
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Text(
                            tag.replace('_', ' '),
                            color = g.color,
                            fontSize = 14.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                                .combinedClickable(onClick = { onTag(tag) }, onLongClick = { menu = true })
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        TagMenu(tag, g.category, menu, { menu = false })
                    }
                }
            }
        }
    }
}

internal fun dtext(s: String): String = s
    .replace(Regex("\\[quote\\]", RegexOption.IGNORE_CASE), "> ")
    .replace(Regex("\\[/?[a-z]+(=[^\\]]*)?\\]", RegexOption.IGNORE_CASE), "")
    .replace(Regex("\"([^\"]+)\":\\[?(https?://[^\\s\\]]+)\\]?"), "$1")
    .replace(Regex("<[^>]+>"), "")
    .trim()

/** Loads and lists the comments and the translation notes of a post. */
@Composable
private fun CommentsSection(id: Long) {
    var comments by remember(id) { mutableStateOf<List<DanbooruApi.Comment>?>(null) }
    var notes by remember(id) { mutableStateOf<List<DanbooruApi.Note>>(emptyList()) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        runCatching { comments = DanbooruApi.comments(id) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; failed = true }
        runCatching { notes = DanbooruApi.notes(id) }
    }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        val c = comments
        if (c == null && !failed) Text("Loading…", color = Muted, fontSize = 14.sp)
        if (failed) Text("Couldn't load comments. Check your connection.", color = Muted, fontSize = 14.sp)
        if (c != null && c.isEmpty()) Text("No comments.", color = Muted, fontSize = 14.sp)
        c?.forEach {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${it.author} · ${it.date} · score ${it.score}", fontSize = 12.sp, color = Muted)
                Text(dtext(it.body), fontSize = 15.sp)
            }
        }
        if (notes.isNotEmpty()) {
            Text("Notes on the image", Modifier.padding(top = 10.dp, bottom = 2.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Muted)
            notes.forEach { Text("• " + dtext(it.body), Modifier.padding(vertical = 2.dp), fontSize = 15.sp) }
        }
    }
}
