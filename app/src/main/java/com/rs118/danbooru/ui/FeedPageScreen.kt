package com.rs118.danbooru.ui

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.FeedViewModel
import com.rs118.danbooru.Post
import com.rs118.danbooru.tagList

enum class FeedKind { ForYou, Favorites, Search }

/**
 * A feed on a page of its own (For You, your favorites, or a tag search). The top bar hides while you
 * scroll down and comes back when you scroll up. A search shows its tags: x takes one off, + adds one.
 */
@Composable
fun FeedPageScreen(
    vm: FeedViewModel,
    kind: FeedKind,
    grid: LazyStaggeredGridState,
    onBack: () -> Unit,
    onOpen: (Post) -> Unit,
    onMore: (Post) -> Unit,
) {
    val toTop = rememberToTop(grid)
    val bars = rememberBars(grid)
    var adding by remember { mutableStateOf(false) }
    val view = rememberViewOptions(feedViewKey(vm))
    LaunchedEffect(vm.feedVersion) { grid.scrollToItem(0); bars.visible = true }

    Box(Modifier.fillMaxSize().background(AppBackground).nestedScroll(bars.connection)) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(bars.visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.background(AppBackground).statusBarsPadding()) {
                    when (kind) {
                        FeedKind.ForYou -> TitleBar("For You", onBack)
                        FeedKind.Favorites -> TitleBar("Favorites", onBack)
                        FeedKind.Search -> SearchHeader(
                            tags = vm.tags.tagList(),
                            onBack = onBack,
                            onRemove = { t ->
                                val rest = vm.tags.tagList().filter { it != t }
                                if (rest.isEmpty()) onBack() else vm.search(rest.joinToString(" "), learn = false)
                            },
                            onAdd = { adding = true },
                        )
                    }
                    if (vm.posts.isNotEmpty()) ViewBar(view, vm.posts)
                }
            }
            FeedGrid(vm, grid, toTop, onOpen, onMore, bottomPad = 40.dp, Modifier.weight(1f), view)
        }
        ToTopButton(toTop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp))
        if (!bars.visible) StatusScrim(Modifier.align(Alignment.TopStart))
    }

    if (adding) AddTagDialog(
        onDismiss = { adding = false },
        onAdd = { t ->
            adding = false
            if (t.isNotBlank() && t !in vm.tags.tagList()) vm.search("${vm.tags} $t".trim(), learn = false)
        },
    )
}

@Composable
private fun SearchHeader(tags: List<String>, onBack: () -> Unit, onRemove: (String) -> Unit, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        LazyRow(
            Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(tags, key = { it }) { t ->
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray).padding(start = 12.dp, top = 2.dp, bottom = 2.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t.replace('_', ' '), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { onRemove(t) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, "Remove $t", Modifier.size(16.dp))
                    }
                }
            }
            item(key = "add") {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(PinGray).clickable(onClick = onAdd),
                    Alignment.Center,
                ) { Icon(Icons.Filled.Add, "Add a tag", Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun AddTagDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    val suggestions = rememberTagSuggestions(input)
    val prefix = if (input.trim().startsWith("-")) "-" else ""
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a tag") },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Tag (start with - to leave it out)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAdd(input.asTag()) }),
                    modifier = Modifier.fillMaxWidth(),
                )
                suggestions.take(6).forEach { s ->
                    Text(
                        s.label.ifBlank { s.value.replace('_', ' ') },
                        Modifier.fillMaxWidth().clickable { onAdd(prefix + s.value) }.padding(vertical = 10.dp),
                        color = categoryColor(s.category), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(input.asTag()) }, enabled = input.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Identifies the sort and filter of one feed page. */
fun feedViewKey(vm: FeedViewModel) = "feed:${System.identityHashCode(vm)}"
