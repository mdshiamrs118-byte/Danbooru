package com.example.danbooru

import androidx.compose.runtime.mutableStateListOf

/** The images picked in multi-select mode, in the order they were picked. */
object Selection {
    val posts = mutableStateListOf<Post>()
    val active: Boolean get() = posts.isNotEmpty()

    fun has(id: Long) = posts.any { it.id == id }

    /** Adds or removes. Removing the last one leaves selection mode. */
    fun toggle(post: Post) {
        if (!posts.removeAll { it.id == post.id }) posts.add(post)
    }

    fun clear() = posts.clear()

    /** True when "See more like this" is on for everything selected. */
    fun allSeeMore() = active && posts.all { Interests.boostedTags(it.id) != null }

    /** Turns "See more like this" on for all selected, or off when all already have it. Returns the new state. */
    fun toggleSeeMore(): Boolean {
        if (allSeeMore()) {
            posts.forEach { Interests.undoSeeMore(it.id) }
            return false
        }
        posts.forEach { Interests.seeMore(it) }
        return true
    }
}
