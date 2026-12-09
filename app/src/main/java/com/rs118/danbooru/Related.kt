package com.rs118.danbooru

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Endless "More to explore" list for one post.
 * Tag streams are read in priority order: character + artist together, then each character,
 * each artist, each copyright, then each general tag. A stream is read page by page until it
 * runs out, then the next stream starts.
 */
class RelatedFeed(post: Post, private val scope: CoroutineScope) {
    val posts = mutableStateListOf<Post>()
    var loading by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    private val sources: List<String> = run {
        val ch = post.character.tagList()
        val ar = post.artist.tagList()
        buildList {
            if (ch.isNotEmpty() && ar.isNotEmpty()) add("${ch[0]} ${ar[0]}")
            addAll(ch)
            addAll(ar)
            addAll(post.copyright.tagList())
            addAll(post.general.tagList())
        }.distinct()
    }
    private var si = 0
    private var page = 1
    private val seen = hashSetOf(post.id)

    fun loadMore() {
        if (loading || done) return
        loading = true
        scope.launch {
            try {
                var added = 0
                var tries = 0
                while (added == 0 && !done && tries < 12) {
                    tries++
                    if (si >= sources.size) { done = true; break }
                    val r = DanbooruApi.posts(withRatings(sources[si], AppSettings.ratings), page, LIMIT)
                    // a short page is normal (hidden posts); only an empty one means this tag is used up
                    if (r.isEmpty()) { si++; page = 1 } else page++
                    val fresh = r.filter { it.usable && AppSettings.allows(it.rating) && seen.add(it.id) }
                    posts += fresh
                    added += fresh.size
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // keep position; the next scroll retries
            } finally {
                loading = false
            }
        }
    }

    private companion object { const val LIMIT = 30 }
}
