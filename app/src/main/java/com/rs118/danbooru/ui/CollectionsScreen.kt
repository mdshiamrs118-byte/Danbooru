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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.rs118.danbooru.Collections
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import com.rs118.danbooru.Themes

/** The row on the Account page. */
@Composable
fun CollectionsRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Folder, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Collections", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            val n = Collections.folders.size
            Text(if (n == 0) "Your own folders of posts" else "$n collection${if (n == 1) "" else "s"}", fontSize = 13.sp, color = Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
private fun NameDialog(title: String, start: String, onDone: (String) -> Boolean, onClose: () -> Unit) {
    var text by remember { mutableStateOf(start) }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                text, { text = it; bad = false }, singleLine = true, isError = bad,
                supportingText = { if (bad) Text("Empty, or that name is already used") },
            )
        },
        confirmButton = { TextButton(onClick = { if (onDone(text)) onClose() else bad = true }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** All collections; tap one to open it. */
@Composable
fun CollectionsScreen(onBack: () -> Unit, onOpenFolder: (String) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Collections", onBack) {
            IconButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, "New collection") }
        }
        if (Collections.folders.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text(
                    "No collections yet.\nTap + to make one, then add posts from the post menu or the hold menu.",
                    textAlign = TextAlign.Center, color = Muted,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(Collections.folders, key = { it.name }) { f ->
                    BoardCard(
                        f.name,
                        "${f.posts.size} post${if (f.posts.size == 1) "" else "s"}",
                        f.posts.filter { AppSettings.allows(it.rating) }.take(3),
                        { onOpenFolder(f.name) },
                        Modifier,
                    )
                }
            }
        }
    }
    if (creating) NameDialog("New collection", "", { Collections.create(it) }, { creating = false })
}

/** One collection's posts, with rename and delete. */
@Composable
fun CollectionScreen(name: String, onBack: () -> Unit, onOpen: (List<Post>, Post) -> Unit, onMore: (Post) -> Unit) {
    var shown by remember { mutableStateOf(name) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val folder = Collections.find(shown)
    val posts = folder?.posts.orEmpty().filter { AppSettings.allows(it.rating) }
    val view = rememberViewOptions("folder:$name")
    val entries = view.rememberEntries(posts)
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar(shown, onBack) {
            IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, "Rename") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Filled.Delete, "Delete collection") }
        }
        if (posts.isNotEmpty()) ViewBar(view, posts)
        if (posts.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text("Nothing here yet.", textAlign = TextAlign.Center, color = Muted)
            }
        } else {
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
    if (renaming) NameDialog("Rename collection", shown, { n -> Collections.rename(shown, n).also { ok -> if (ok) shown = n.trim() } }, { renaming = false })
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete \"$shown\"?") },
        text = { Text("The posts themselves are not deleted.") },
        confirmButton = { TextButton(onClick = { Collections.delete(shown); deleting = false; onBack() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
    )
}

/** Shown when "Add to collection" is chosen: tick the collections the post should be in. */
@Composable
fun CollectionPicker() {
    val posts = Collections.pickFor
    if (posts.isEmpty()) return
    var creating by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { Collections.pickFor = emptyList() },
        title = { Text("Add to collection") },
        text = {
            Column {
                if (Collections.folders.isEmpty()) Text("No collections yet. Make the first one.", color = Muted)
                Collections.folders.forEach { f ->
                    val has = Collections.containsAll(f.name, posts)
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val added = Collections.toggle(f.name, posts)
                            Library.toast(if (added) "Added to ${f.name}" else "Removed from ${f.name}")
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Folder, null)
                        Text(f.name, Modifier.weight(1f).padding(start = 12.dp), fontSize = 16.sp)
                        if (has) Icon(Icons.Filled.Check, null)
                    }
                }
                TextButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Text("  New collection") }
            }
        },
        confirmButton = { TextButton(onClick = { Collections.pickFor = emptyList() }) { Text("Done") } },
    )
    if (creating) NameDialog("New collection", "", { n -> Collections.create(n).also { ok -> if (ok) Collections.add(n.trim(), posts) } }, { creating = false })
}
