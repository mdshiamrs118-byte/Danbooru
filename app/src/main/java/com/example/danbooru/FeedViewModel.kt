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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.random.Random

class FeedViewModel : ViewModel() {
    var tags by mutableStateOf("")
        private set
    var forYou by mutableStateOf(false)
        private set
    val posts = mutableStateListOf<Post>()
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var endReached by mutableStateOf(false)
        private set
    /** Goes up whenever the feed switches to another search or For You (the home screen scrolls to the top). */
    var feedVersion by mutableIntStateOf(0)
        private set

    private var page = 1
    private var job: Job? = null
    private var seq = 0
    private val tagPages = HashMap<String, Int>()
    private val exhausted = HashSet<String>()
    private var forYouError: Exception? = null

    init { refresh() }

    /** Shows the posts of a tag search. [learn] = false for taps on the top-bar tags (they come from what is learned already). */
    fun search(t: String, learn: Boolean = true) {
        val clean = t.trim()
        if (clean == tags && !forYou) return
        tags = clean
        forYou = false
        feedVersion++
        if (learn && clean.isNotEmpty()) Interests.noteSearch(clean)
        posts.clear()
        refresh()
    }

    fun showForYou() {
        if (forYou) return
        forYou = true
        feedVersion++
        tags = ""
        posts.clear()
        refresh()
    }

    fun hide(post: Post) { posts.remove(post) }

    fun refresh() {
        page = 1
        endReached = false
        refreshing = true
        tagPages.clear()
        exhausted.clear()
        load(replace = true)
    }

    fun loadMore() {
        if (loading || endReached) return
        load(replace = false)
    }

    private fun load(replace: Boolean) {
        job?.cancel()
        val mine = ++seq
        loading = true
        error = null
        job = viewModelScope.launch {
            try {
                var cleared = !replace
                var added = 0
                var tries = 0
                // batches the rating filter empties out are skipped
                while (added == 0 && tries < 5 && !endReached) {
                    tries++
                    val result = if (forYou) fetchForYou() else fetchPage()
                    if (mine != seq) return@launch
                    if (!cleared) { posts.clear(); cleared = true }
                    val have = posts.map { it.id }.toSet()
                    val fresh = result.filter { it.usable && AppSettings.allows(it.rating) && it.id !in have }
                    posts += fresh
                    added += fresh.size
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine == seq) error = e.message ?: "Something went wrong"
            } finally {
                if (mine == seq) { loading = false; refreshing = false }
            }
        }
    }

    private suspend fun fetchPage(): List<Post> {
        val r = DanbooruApi.posts(tags, page)
        if (r.isEmpty()) endReached = true else page++
        return r
    }

    /**
     * For You: a few of your tags are drawn at random (stronger intensity and higher priority = drawn more often)
     * and each gives more posts the higher its intensity is. Sometimes a random explore tag is mixed in.
     */
    private suspend fun fetchForYou(): List<Post> = coroutineScope {
        val pool = Interests.pool().filter { it.tag !in exhausted }
        val picks = Interests.pick(pool, 4)
        val extra = if (AppSettings.exploreChips && Random.nextFloat() < 0.3f)
            Interests.explore.filter { it !in exhausted }.randomOrNull() else null
        if (picks.isEmpty() && extra == null) {
            endReached = true
            return@coroutineScope emptyList<Post>()
        }
        val jobs = picks.map { i -> async { fetchTag(i.tag, 8 + 6 * i.intensity) } } +
            listOfNotNull(extra?.let { t -> async { fetchTag(t, 10) } })
        val all = jobs.awaitAll().flatten().shuffled()
        if (all.isEmpty()) forYouError?.let { forYouError = null; throw it }
        all
    }

    private suspend fun fetchTag(tag: String, limit: Int): List<Post> {
        val p = tagPages[tag] ?: 1
        return try {
            val r = DanbooruApi.posts(tag, p, limit)
            if (r.size < limit) exhausted.add(tag) else tagPages[tag] = p + 1
            r
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            forYouError = e
            emptyList()
        }
    }
}
