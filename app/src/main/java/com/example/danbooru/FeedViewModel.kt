package com.example.danbooru

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class FeedViewModel : ViewModel() {
    var tags by mutableStateOf("")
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

    private var page = 1
    private var job: Job? = null
    private var seq = 0

    init { refresh() }

    fun search(t: String) {
        val clean = t.trim()
        if (clean == tags) return
        tags = clean
        posts.clear()
        refresh()
    }

    fun hide(post: Post) { posts.remove(post) }

    fun refresh() {
        page = 1
        endReached = false
        refreshing = true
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
                // pages that the rating filter empties out are skipped
                while (added == 0 && tries < 5 && !endReached) {
                    tries++
                    val result = DanbooruApi.posts(tags, page)
                    if (mine != seq) return@launch
                    if (!cleared) { posts.clear(); cleared = true }
                    if (result.isEmpty()) {
                        endReached = true
                    } else {
                        page++
                        val have = posts.map { it.id }.toSet()
                        val fresh = result.filter { it.usable && AppSettings.allows(it.rating) && it.id !in have }
                        posts += fresh
                        added += fresh.size
                    }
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
}
