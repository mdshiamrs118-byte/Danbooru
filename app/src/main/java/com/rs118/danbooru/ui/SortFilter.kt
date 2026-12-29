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
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.Switch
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
    Date("Date"),
    Size("Size"),
    Name("Name"),
    Artist("Group by artist"),
    Character("Group by character"),
    Random("Random"),
}

/** A line in a sorted grid: a group title, or a post. */
sealed interface Entry {
    class Header(val key: String, val label: String, val count: Int) : Entry
    class Item(val post: Post) : Entry
}

/** How one page's posts are sorted and filtered. Make one per page with [rememberViewOptions]. */
class ViewOptions {
    var sort by mutableStateOf(SortBy.Default)
    /** Turns the order around (oldest first, smallest first, Z to A, fewest first). */
    var flip by mutableStateOf(false)
    /** Decides the random order; a new number reshuffles. */
    var seed by mutableStateOf(System.nanoTime())
    fun reshuffle() { seed = System.nanoTime() }
    var artists by mutableStateOf(emptySet<String>())
    var characters by mutableStateOf(emptySet<String>())
    var tags by mutableStateOf(emptySet<String>())

    val filtering: Boolean get() = artists.isNotEmpty() || characters.isNotEmpty() || tags.isNotEmpty()
    val active: Boolean get() = filtering || sort != SortBy.Default
    val filterCount: Int get() = artists.size + characters.size + tags.size

    fun clearFilters() { artists = emptySet(); characters = emptySet(); tags = emptySet() }
    fun reset() { clearFilters(); sort = SortBy.Default; flip = false }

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
            SortBy.Date -> list.sortedBy { it.createdAt }.let { if (flip) it else it.asReversed() }.map { Entry.Item(it) }
            SortBy.Size -> list.sortedBy { it.fileSize }.let { if (flip) it else it.asReversed() }.map { Entry.Item(it) }
            SortBy.Name -> list.sortedWith(compareBy({ it.title.lowercase() }, { it.id })).let { if (flip) it.asReversed() else it }.map { Entry.Item(it) }
            SortBy.Artist -> grouped(list, "No artist") { it.artist.tagList().firstOrNull() }
            SortBy.Character -> grouped(list, "No character") { it.character.tagList().firstOrNull() }
            SortBy.Random -> list.shuffled(kotlin.random.Random(seed)).map { Entry.Item(it) }
        }
    }

    /** What the order is, in words ("Newest first"), following [flip]. */
    fun describe(s: SortBy = sort): String = when (s) {
        SortBy.Default -> "The page's own order"
        SortBy.Date -> if (flip) "Oldest first" else "Newest first"
        SortBy.Size -> if (flip) "Smallest first" else "Largest first"
        SortBy.Name -> if (flip) "Z to A" else "A to Z"
        SortBy.Artist, SortBy.Character -> if (flip) "Fewest images first" else "Most images first"
        SortBy.Random -> "A new order each time"
    }

    private fun grouped(list: List<Post>, none: String, key: (Post) -> String?): List<Entry> {
        val groups = list.groupBy { key(it).orEmpty() }
        val named = groups.entries.filter { it.key.isNotEmpty() }
            .sortedWith(compareByDescending<Map.Entry<String, List<Post>>> { it.value.size }.thenBy { it.key })
        val order = (if (flip) named.asReversed() else named) + groups.entries.filter { it.key.isEmpty() }   // "none" stays last
        return order.flatMap { (k, ps) ->
            listOf<Entry>(Entry.Header(k.ifEmpty { "-" }, k.replace('_', ' ').ifEmpty { none }, ps.size)) + ps.map { Entry.Item(it) }
        }
    }
}

/** The sort and filter of every open page, by key, so the image viewer and the slideshow can follow the page's order. */
object PageViews {
    private val map = HashMap<String, ViewOptions>()
    fun of(key: String): ViewOptions = map.getOrPut(key) { ViewOptions() }
    /** [list] in the order the page shows it (the list itself when nothing is changed). */
    fun sorted(key: String, list: List<Post>): List<Post> {
        val v = map[key]
        return if (v == null || !v.active) list else v.posts(list)
    }
}

@Composable
fun rememberViewOptions(key: String? = null): ViewOptions =
    if (key == null) remember { ViewOptions() } else remember(key) { PageViews.of(key) }

/** The entries of [all] for the grid; recomputed when the list, the sort or the filter changes. */
@Composable
fun ViewOptions.rememberEntries(all: List<Post>): List<Entry> =
    remember(all, all.size, sort, flip, seed, artists, characters, tags) { entries(all) }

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
    var open by remember { mutableStateOf(0) }   // 0 closed, 1 sort, 2 filter
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
            selected = view.sort != SortBy.Default, onClick = { open = 1 },
            label = { Text(if (view.sort == SortBy.Default) "Sort" else view.sort.label + if (view.flip && view.sort != SortBy.Random) " (flipped)" else "") },
            leadingIcon = { Icon(Icons.Outlined.Sort, null, Modifier.padding(0.dp)) },
        )
        FilterChip(
            selected = view.filtering, onClick = { open = 2 },
            label = { Text(if (view.filtering) "Filter (${view.filterCount})" else "Filter") },
            leadingIcon = { Icon(Icons.Outlined.FilterList, null) },
        )
        if (view.sort == SortBy.Random) IconButton(onClick = { view.reshuffle() }) { Icon(Icons.Outlined.Shuffle, "Shuffle again") }
        if (view.active) TextButton(onClick = { view.reset() }) { Text("Reset") }
    }
    if (open != 0) ViewSheet(view, posts, sortMode = open == 1) { open = 0 }
}

private enum class Tab(val label: String) { Sort("Sort"), Artists("Artists"), Characters("Characters"), Tags("Tags") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSheet(view: ViewOptions, posts: List<Post>, sortMode: Boolean, onClose: () -> Unit) {
    var tab by remember { mutableStateOf(if (sortMode) Tab.Sort else Tab.Artists) }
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
                if (!sortMode) Tab.entries.filter { it != Tab.Sort }.forEach { t ->
                    val n = when (t) { Tab.Artists -> view.artists.size; Tab.Characters -> view.characters.size; Tab.Tags -> view.tags.size; else -> 0 }
                    FilterChip(
                        selected = tab == t, onClick = { tab = t; query = "" },
                        label = { Text(if (n > 0) "${t.label} $n" else t.label, maxLines = 1) },
                    )
                }
            }
            when (tab) {
                Tab.Sort -> LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(SortBy.entries.toList(), key = { it.name }) { s ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { view.sort = s }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(view.sort == s, { view.sort = s })
                            Column(Modifier.weight(1f)) {
                                Text(s.label, fontSize = 16.sp)
                                if (s != SortBy.Default) Text(view.describe(s), fontSize = 12.sp, color = Muted)
                            }
                        }
                    }
                    item(key = "flip") {
                        val can = view.sort != SortBy.Default && view.sort != SortBy.Random
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text("Flip the order", fontSize = 16.sp, color = if (can) androidx.compose.ui.graphics.Color.Unspecified else Muted)
                                Text("Turns the sort around", fontSize = 12.sp, color = Muted)
                            }
                            Switch(view.flip, { view.flip = it }, enabled = can)
                        }
                    }
                    item(key = "shuffle") {
                        if (view.sort == SortBy.Random) TextButton(onClick = { view.reshuffle() }) { Text("Shuffle again") }
                    }
                }
                Tab.Artists -> NameList("artists", artistNames, view.artists, query, { query = it }) { view.artists = it }
                Tab.Characters -> NameList("characters", characterNames, view.characters, query, { query = it }) { view.characters = it }
                Tab.Tags -> NameList("tags", tagNames, view.tags, query, { query = it }, "Shows posts that have all the chosen tags") { view.tags = it }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                if (sortMode) TextButton(onClick = { view.sort = SortBy.Default; view.flip = false }, enabled = view.sort != SortBy.Default) { Text("Reset sort") }
                else TextButton(onClick = { view.clearFilters() }, enabled = view.filtering) { Text("Clear filters") }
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
