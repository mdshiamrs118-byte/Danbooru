package com.example.danbooru

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** State of the Tags page: the search / filter choices and the loaded list. Survives closing the page. */
class TagsViewModel : ViewModel() {
    var query by mutableStateOf("")
    var category by mutableIntStateOf(-1)        // -1 any, 1 artist, 4 character, 0 general, 3 copyright, 5 meta
    var order by mutableStateOf("count")         // newest | count | name
    var deprecated by mutableIntStateOf(0)       // 0 any, 1 yes, 2 no
    var hasWiki by mutableIntStateOf(0)
    var hasArtist by mutableIntStateOf(0)
    var hideEmpty by mutableStateOf(true)

    val tags = mutableStateListOf<TagRow>()
    var loading by mutableStateOf(false)
        private set
    var endReached by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** The filter key of the list on screen; "" until the first load. */
    var loadedKey by mutableStateOf("")
        private set

    val key: String get() = listOf(query.trim(), category, order, deprecated, hasWiki, hasArtist, hideEmpty).joinToString("|")

    private var page = 1
    private var seq = 0
    private var job: Job? = null
    private val seen = HashSet<String>()

    fun reload() {
        job?.cancel()
        seq++
        loadedKey = key
        page = 1
        endReached = false
        error = null
        seen.clear()
        tags.clear()
        fetch(seq)
    }

    fun loadMore() {
        if (loading || endReached || tags.isEmpty()) return
        fetch(seq)
    }

    fun retry() { if (tags.isEmpty()) reload() else fetch(seq) }

    private fun tri(v: Int): Boolean? = when (v) { 1 -> true; 2 -> false; else -> null }

    private fun fetch(mine: Int) {
        loading = true
        error = null
        job = viewModelScope.launch {
            try {
                val rows = DanbooruApi.tags(
                    name = query, category = category.takeIf { it >= 0 }, order = order,
                    deprecated = tri(deprecated), hasWiki = tri(hasWiki), hasArtist = tri(hasArtist),
                    hideEmpty = hideEmpty, page = page,
                )
                if (mine != seq) return@launch
                tags.addAll(rows.filter { seen.add(it.name) })
                page++
                if (rows.size < 60) endReached = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine == seq) error = e.message ?: "Couldn't load tags"
            } finally {
                if (mine == seq) loading = false
            }
        }
    }
}
