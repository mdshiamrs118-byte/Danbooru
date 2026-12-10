package com.rs118.danbooru

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/**
 * One feed of posts. The home page has one (all posts); every tag search, For You and the favorites page
 * opens with its own, so each keeps its own place and posts.
 */
class FeedViewModel(startTags: String, startForYou: Boolean) : ViewModel() {
    constructor() : this("", false)

    var tags by mutableStateOf(asPostQuery(startTags))
        private set
    var forYou by mutableStateOf(startForYou)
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
    private val buffer = LinkedHashMap<Long, Post>()   // fetched for For You but not shown yet
    private val seen = LinkedHashSet<Long>()           // shown in For You before; ranked lower after a refresh

    init { refresh() }

    /** Shows the posts of a tag search. [learn] = false for taps on the top-bar tags (they come from what is learned already). */
    fun search(t: String, learn: Boolean = true) {
        val clean = asPostQuery(t)
        if (clean == tags && !forYou) return
        tags = clean
        forYou = false
        feedVersion++
        if (learn && clean.isNotEmpty()) Interests.noteSearch(clean)
        posts.clear()
        refresh()
    }

    fun hide(post: Post) { posts.remove(post) }

    /** The page this feed belongs to was closed. */
    fun close() { job?.cancel() }

    fun refresh() {
        page = 1
        endReached = false
        refreshing = true
        tagPages.clear()
        exhausted.clear()
        buffer.clear()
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
        val r = DanbooruApi.posts(withRatings(tags, AppSettings.ratings), page)
        if (r.isEmpty()) endReached = true else page++
        return r
    }

    /**
     * For You: posts are collected for a few of your tags (stronger tags are drawn more often),
     * then every collected post is ranked against your whole profile.
     */
    private suspend fun fetchForYou(): List<Post> = coroutineScope {
        Interests.rebuild()
        val pool = Interests.pool().filter { it.tag !in exhausted }
        val picks = Interests.pick(pool, 5)
        val extra = if (AppSettings.exploreChips)
            Interests.explore.filter { it !in exhausted }.randomOrNull() else null

        val liked = HashSet<Long>()
        Library.posts.forEach { liked.add(it.id) }
        Favorites.posts.forEach { liked.add(it.id) }
        val shown = if (refreshing) emptySet<Long>() else posts.mapTo(HashSet()) { it.id }
        fun wanted(p: Post) = p.usable && AppSettings.allows(p.rating) && p.id !in liked && p.id !in shown

        val jobs = picks.map { i -> async { fetchMixed(i.tag) } }
        val extraJob = extra?.let { t -> async { fetchTag(t, t, 10) } }
        jobs.awaitAll().flatten().filter(::wanted).forEach { buffer[it.id] = it }
        val surprises = extraJob?.await().orEmpty().filter { wanted(it) && it.id !in buffer }.shuffled().take(3)

        if (buffer.isEmpty() && surprises.isEmpty()) {
            forYouError?.let { forYouError = null; throw it }
            if (picks.all { it.tag in exhausted }) endReached = true
            return@coroutineScope emptyList<Post>()
        }
        forYouError = null

        val weights = Interests.items.filter { it.enabled && Interests.active(it) }.associate { it.tag to Interests.weight(it) }
        val waiting = buffer.values.filter(::wanted)
        val seenBefore = seen.toHashSet()
        // ranking a few hundred posts is done away from the screen thread
        val (ranked, batch) = withContext(Dispatchers.Default) {
            val order = waiting
                .map { p -> p to Recommender.score(p, weights) + Random.nextDouble() * 0.35 - (if (p.id in seenBefore) 1.0 else 0.0) }
                .sortedByDescending { it.second }
                .map { it.first }
            order to Recommender.diversify(order, 30)
        }
        val out = batch.toMutableList()
        out.forEach { buffer.remove(it.id) }
        // keep the best of what is left for the next batch
        val keep = ranked.filter { it.id in buffer }.take(150)
        buffer.clear()
        keep.forEach { buffer[it.id] = it }
        // a few posts from outside your usual tags
        surprises.forEach { out.add(Random.nextInt(out.size + 1), it) }
        out.forEach { seen.add(it.id) }
        while (seen.size > 1000) seen.remove(seen.first())
        out
    }

    /** Alternates between the newest posts of a tag and its highest scored ones. */
    private suspend fun fetchMixed(tag: String): List<Post> {
        if (':' in tag) return fetchTag(tag, tag, 40)
        val top = "$tag order:score"
        val useTop = (tagPages[top] ?: 1) <= (tagPages[tag] ?: 1) && top !in exhausted
        if (useTop) {
            val r = fetchTag(top, top, 30)
            if (r.isNotEmpty()) return r
            exhausted.add(top)       // empty or too slow on the server: stay with newest
        }
        return fetchTag(tag, tag, 30)
    }

    /** [key] is marked exhausted when [query] has no more pages. */
    private suspend fun fetchTag(query: String, key: String, limit: Int): List<Post> {
        val p = tagPages[query] ?: 1
        return try {
            val r = DanbooruApi.posts(withRatings(query, AppSettings.ratings), p, limit)
            // a short page is normal (hidden posts); only an empty one means the end
            if (r.isEmpty()) exhausted.add(key) else tagPages[query] = p + 1
            r
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            forYouError = e
            emptyList()
        }
    }
}
