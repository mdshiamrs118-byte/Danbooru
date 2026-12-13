package com.rs118.danbooru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Post
import com.rs118.danbooru.tagList
import com.rs118.danbooru.title

enum class SortBy(val label: String) {
    Default("Default order"),
    Newest("Newest first"),
    Oldest("Oldest first"),
    Largest("Largest file first"),
    Smallest("Smallest file first"),
    Name("Name (A to Z)"),
    Artist("Group by artist"),
    Character("Group by character"),
}

/** A line in a sorted grid: a group title, or a post. */
sealed interface Entry {
    class Header(val key: String, val label: String, val count: Int) : Entry
    class Item(val post: Post) : Entry
}

/** How one page's posts are sorted and filtered. Make one per page with [rememberViewOptions]. */
class ViewOptions {
    var sort by mutableStateOf(SortBy.Default)
    var artists by mutableStateOf(emptySet<String>())
    var characters by mutableStateOf(emptySet<String>())
    var tags by mutableStateOf(emptySet<String>())

    val filtering: Boolean get() = artists.isNotEmpty() || characters.isNotEmpty() || tags.isNotEmpty()
    val active: Boolean get() = filtering || sort != SortBy.Default
    val filterCount: Int get() = artists.size + characters.size + tags.size

    fun clearFilters() { artists = emptySet(); characters = emptySet(); tags = emptySet() }
    fun reset() { clearFilters(); sort = SortBy.Default }

    fun matches(p: Post): Boolean {
        if (artists.isNotEmpty() && p.artist.tagList().none { it in artists }) return false
        if (characters.isNotEmpty() && p.character.tagList().none { it in characters }) return false
        if (tags.isNotEmpty()) {
            val have = (p.general.tagList() + p.copyright.tagList()).toSet()
            if (!have.containsAll(tags)) return false      // every chosen tag must be there
        }
        return true
    }

    /** The posts that pass the filter, in the chosen order (groups are flattened). */
    fun posts(all: List<Post>): List<Post> =
        entries(all).mapNotNull { (it as? Entry.Item)?.post }

    fun entries(all: List<Post>): List<Entry> {
        val list = if (filtering) all.filter(::matches) else all
        return when (sort) {
            SortBy.Default -> list.map { Entry.Item(it) }
            SortBy.Newest -> list.sortedByDescending { it.createdAt }.map { Entry.Item(it) }
            SortBy.Oldest -> list.sortedBy { it.createdAt }.map { Entry.Item(it) }
            SortBy.Largest -> list.sortedByDescending { it.fileSize }.map { Entry.Item(it) }
            SortBy.Smallest -> list.sortedBy { it.fileSize }.map { Entry.Item(it) }
            SortBy.Name -> list.sortedWith(compareBy({ it.title.lowercase() }, { it.id })).map { Entry.Item(it) }
            SortBy.Artist -> grouped(list, "No artist") { it.artist.tagList().firstOrNull() }
            SortBy.Character -> grouped(list, "No character") { it.character.tagList().firstOrNull() }
        }
    }

    private fun grouped(list: List<Post>, none: String, key: (Post) -> String?): List<Entry> {
        val groups = list.groupBy { key(it).orEmpty() }
        val order = groups.entries.sortedWith(
            compareBy<Map.Entry<String, List<Post>>> { it.key.isEmpty() }
                .thenByDescending { it.value.size }
                .thenBy { it.key },
        )
        return order.flatMap { (k, ps) ->
            listOf<Entry>(Entry.Header(k.ifEmpty { "-" }, k.replace('_', ' ').ifEmpty { none }, ps.size)) + ps.map { Entry.Item(it) }
        }
    }
}

@Composable
fun rememberViewOptions(): ViewOptions = remember { ViewOptions() }

/** The entries of [all] for the grid; recomputed when the list, the sort or the filter changes. */
@Composable
fun ViewOptions.rememberEntries(all: List<Post>): List<Entry> =
    remember(all, all.size, sort, artists, characters, tags) { entries(all) }

/** Adds the posts (and group titles) to a staggered grid. */
fun LazyStaggeredGridScope.viewItems(entries: List<Entry>, post: @Composable (Post) -> Unit) {
    items(
        entries.size,
        key = { i -> when (val e = entries[i]) { is Entry.Header -> "h-${e.key}"; is Entry.Item -> e.post.id } },
        span = { i -> if (entries[i] is Entry.Header) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane },
    ) { i ->
        when (val e = entries[i]) {
            is Entry.Header -> Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.label, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("${e.count}", color = Muted, fontSize = 14.sp)
            }
            is Entry.Item -> post(e.post)
        }
    }
}

/** The "Sort" and "Filter" buttons under a page's title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewBar(view: ViewOptions, posts: List<Post>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
            selected = view.sort != SortBy.Default, onClick = { open = true },
            label = { Text(if (view.sort == SortBy.Default) "Sort" else view.sort.label) },
            leadingIcon = { Icon(Icons.Outlined.Sort, null, Modifier.padding(0.dp)) },
        )
        FilterChip(
            selected = view.filtering, onClick = { open = true },
            label = { Text(if (view.filtering) "Filter (${view.filterCount})" else "Filter") },
            leadingIcon = { Icon(Icons.Outlined.FilterList, null) },
        )
        if (view.active) TextButton(onClick = { view.reset() }) { Text("Reset") }
    }
    if (open) ViewSheet(view, posts) { open = false }
}

private enum class Tab(val label: String) { Sort("Sort"), Artists("Artists"), Characters("Characters"), Tags("Tags") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSheet(view: ViewOptions, posts: List<Post>, onClose: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.Sort) }
    var query by remember { mutableStateOf("") }
    // every name on this page, most common first, with how many posts have it
    val artistNames = remember(posts, posts.size) { counts(posts) { it.artist.tagList() } }
    val characterNames = remember(posts, posts.size) { counts(posts) { it.character.tagList() } }
    val tagNames = remember(posts, posts.size) { counts(posts) { it.general.tagList() + it.copyright.tagList() } }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppBackground,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tab.entries.forEach { t ->
                    val n = when (t) { Tab.Artists -> view.artists.size; Tab.Characters -> view.characters.size; Tab.Tags -> view.tags.size; else -> 0 }
                    FilterChip(
                        selected = tab == t, onClick = { tab = t; query = "" },
                        label = { Text(if (n > 0) "${t.label} $n" else t.label, maxLines = 1) },
                    )
                }
            }
            when (tab) {
                Tab.Sort -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(SortBy.entries.toList(), key = { it.name }) { s ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { view.sort = s }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(view.sort == s, { view.sort = s })
                            Text(s.label, fontSize = 16.sp)
                        }
                    }
                }
                Tab.Artists -> NameList("artists", artistNames, view.artists, query, { query = it }) { view.artists = it }
                Tab.Characters -> NameList("characters", characterNames, view.characters, query, { query = it }) { view.characters = it }
                Tab.Tags -> NameList("tags", tagNames, view.tags, query, { query = it }, "Shows posts that have all the chosen tags") { view.tags = it }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { view.clearFilters() }, enabled = view.filtering) { Text("Clear filters") }
                TextButton(onClick = onClose) { Text("Done") }
            }
        }
    }
}

private fun counts(posts: List<Post>, names: (Post) -> List<String>): List<Pair<String, Int>> =
    posts.flatMap { names(it).distinct() }.groupingBy { it }.eachCount().toList()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

@Composable
private fun NameList(
    what: String,
    all: List<Pair<String, Int>>,
    chosen: Set<String>,
    query: String,
    onQuery: (String) -> Unit,
    hint: String? = null,
    onChosen: (Set<String>) -> Unit,
) {
    val q = query.trim().lowercase().replace(' ', '_')
    // chosen ones stay on top so they can be unticked
    val shown = remember(all, q, chosen) {
        val l = if (q.isEmpty()) all else all.filter { q in it.first.lowercase() }
        l.sortedByDescending { it.first in chosen }
    }
    OutlinedTextField(
        value = query, onValueChange = onQuery, singleLine = true,
        placeholder = { Text("Search $what on this page") },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, "Clear") } },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    if (hint != null) Text(hint, Modifier.padding(top = 4.dp), fontSize = 12.sp, color = Muted)
    if (all.isEmpty()) Text("No $what on this page.", Modifier.padding(vertical = 16.dp), color = Muted)
    else if (shown.isEmpty()) Text("Nothing matches.", Modifier.padding(vertical = 16.dp), color = Muted)
    LazyColumn(Modifier.heightIn(max = 380.dp)) {
        items(shown, key = { it.first }) { (name, n) ->
            val on = name in chosen
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable { onChosen(if (on) chosen - name else chosen + name) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(on, { onChosen(if (on) chosen - name else chosen + name) })
                Text(name.replace('_', ' '), Modifier.weight(1f), fontSize = 16.sp, maxLines = 1)
                Text("$n", color = Muted, fontSize = 14.sp)
            }
        }
    }
}
