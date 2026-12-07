package com.example.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.danbooru.Actions
import com.example.danbooru.AppSettings
import com.example.danbooru.DanbooruApi
import com.example.danbooru.TagRow
import com.example.danbooru.TagsViewModel
import kotlinx.coroutines.delay

private fun tagColor(c: Int) = when (c) {
    1 -> Color(0xFFC00004)
    3 -> Color(0xFFA800AA)
    4 -> Color(0xFF00AB2C)
    5 -> Color(0xFFD97B00)
    else -> Color(0xFF0075F8)
}

private fun categoryName(c: Int) = when (c) {
    1 -> "Artist"; 3 -> "Copyright"; 4 -> "Character"; 5 -> "Meta"; else -> "General"
}

private fun countText(n: Long): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 10_000 -> "${n / 1_000}k"
    n >= 1_000 -> String.format(java.util.Locale.US, "%.1fk", n / 1_000.0)
    else -> n.toString()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsScreen(vm: TagsViewModel, onBack: () -> Unit, onSearch: (String) -> Unit) {
    var filtersOpen by remember { mutableStateOf(false) }
    var viewDialog by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<TagRow?>(null) }
    val ctx = LocalContext.current
    val gridState = rememberLazyGridState()

    // reload whenever a search / filter choice changes (typing waits a moment first)
    val key = vm.key
    LaunchedEffect(key) {
        if (key == vm.loadedKey) return@LaunchedEffect
        if (vm.loadedKey.isNotEmpty()) delay(350)
        vm.reload()
    }
    LaunchedEffect(vm.loadedKey) { gridState.scrollToItem(0) }

    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 12
        }
    }
    LaunchedEffect(nearEnd, vm.tags.size) { if (nearEnd && AppSettings.tagEndless) vm.loadMore() }

    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Tags", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { filtersOpen = !filtersOpen }) {
                Icon(Icons.Filled.FilterList, "Filters", tint = if (filtersOpen) PinRed else Color.Black)
            }
            IconButton(onClick = { viewDialog = true }) { Icon(Icons.Filled.ViewModule, "View type") }
        }

        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            singleLine = true,
            placeholder = { Text("Search tags (* is a wildcard)") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) IconButton(onClick = { vm.query = "" }) { Icon(Icons.Filled.Close, "Clear") }
            },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )

        if (filtersOpen) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterLabel("Category")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-1 to "Any", 1 to "Artist", 4 to "Character", 0 to "General", 3 to "Copyright", 5 to "Meta").forEach { (c, label) ->
                        Pill(label, vm.category == c) { vm.category = c }
                    }
                }
                FilterLabel("Order")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("newest" to "Newest", "count" to "Count", "name" to "Name").forEach { (o, label) ->
                        Pill(label, vm.order == o) { vm.order = o }
                    }
                }
                TriRow("Is deprecated?", vm.deprecated) { vm.deprecated = it }
                TriRow("Has wiki?", vm.hasWiki) { vm.hasWiki = it }
                TriRow("Has artist?", vm.hasArtist) { vm.hasArtist = it }
                Row(
                    Modifier.fillMaxWidth().clickable { vm.hideEmpty = !vm.hideEmpty },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = vm.hideEmpty, onCheckedChange = { vm.hideEmpty = it })
                    Text("Hide empty?", fontSize = 16.sp)
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(AppSettings.tagColumns),
            state = gridState,
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            items(vm.tags, key = { it.name }) { t ->
                TagCard(t, onClick = { onSearch(t.name) }, onSeeMore = { details = t }, onCopy = { Actions.copyTag(ctx, t.name) })
            }
            if (!AppSettings.tagEndless && !vm.endReached && !vm.loading && vm.tags.isNotEmpty() && vm.error == null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) {
                        TextButton(onClick = vm::loadMore) { Text("Load more") }
                    }
                }
            }
            vm.error?.let { msg ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(msg, color = Color.Gray)
                        TextButton(onClick = vm::retry) { Text("Retry") }
                    }
                }
            }
            if (vm.loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    }
                }
            }
            if (!vm.loading && vm.error == null && vm.tags.isEmpty() && vm.loadedKey.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("No tags found", Modifier.fillMaxWidth().padding(24.dp), color = Color.Gray)
                }
            }
        }
    }

    if (viewDialog) {
        AlertDialog(
            onDismissRequest = { viewDialog = false },
            title = { Text("Tag view") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { AppSettings.changeTagEndless(!AppSettings.tagEndless) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Endless scrolling", fontSize = 17.sp)
                            Text("Off shows a Load more button at the end", fontSize = 13.sp, color = Color.Gray)
                        }
                        Switch(checked = AppSettings.tagEndless, onCheckedChange = { AppSettings.changeTagEndless(it) })
                    }
                    Text("Columns", fontSize = 17.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..4).forEach { n -> Pill("$n", AppSettings.tagColumns == n) { AppSettings.changeTagColumns(n) } }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { viewDialog = false }) { Text("Done") } },
        )
    }

    details?.let { t ->
        AlertDialog(
            onDismissRequest = { details = null },
            title = { Text(t.name.replace('_', ' '), color = tagColor(t.category)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetailLine("Category", categoryName(t.category))
                    DetailLine("Posts", String.format(java.util.Locale.US, "%,d", t.postCount))
                    DetailLine("Deprecated", if (t.deprecated) "Yes" else "No")
                    if (t.createdAt.isNotBlank()) DetailLine("Created", t.createdAt.substringBefore('T'))
                    DetailLine("Search name", t.name)
                    TextButton(onClick = { Actions.openUrl(ctx, "${DanbooruApi.BASE}/wiki_pages/${t.name}") }) { Text("Open wiki page") }
                }
            },
            confirmButton = { TextButton(onClick = { details = null; onSearch(t.name) }) { Text("Search") } },
            dismissButton = { TextButton(onClick = { details = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun TagCard(tag: TagRow, onClick: () -> Unit, onSeeMore: () -> Unit, onCopy: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PinGray).clickable(onClick = onClick)
            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tagColor(tag.category)))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                tag.name.replace('_', ' '), color = tagColor(tag.category), fontSize = 15.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                countText(tag.postCount) + if (tag.deprecated) " · deprecated" else "",
                fontSize = 12.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.MoreVert, "More", Modifier.size(20.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("See more") }, onClick = { menu = false; onSeeMore() })
                DropdownMenuItem(text = { Text("Copy") }, onClick = { menu = false; onCopy() })
            }
        }
    }
}

@Composable
private fun FilterLabel(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row {
        Text("$label: ", fontSize = 15.sp, color = Color.Gray)
        Text(value, fontSize = 15.sp)
    }
}

/** Any / Yes / No choice: 0 = any, 1 = yes, 2 = no. */
@Composable
private fun TriRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Any", "Yes", "No").forEachIndexed { i, l -> Pill(l, value == i) { onChange(i) } }
        }
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.White else Color.Black,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) PinRed else PinGray)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}
