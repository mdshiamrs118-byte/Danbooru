package com.rs118.danbooru

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Artists you follow. For each one the newest post you have seen is remembered, so newer ones show as new. */
object Following {
    private lateinit var prefs: SharedPreferences

    /** Followed artist tags, in the order they were followed. */
    val artists = mutableStateListOf<String>()
    private val seen = HashMap<String, Long>()

    /** The newest posts of each followed artist, loaded by [refresh]. */
    val latest = mutableStateMapOf<String, List<Post>>()
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        prefs.getString("following", "").orEmpty().lines().forEach { line ->
            val tag = line.substringBefore('\t').trim()
            if (tag.isNotEmpty() && tag !in artists) {
                artists.add(tag)
                seen[tag] = line.substringAfter('\t', "0").trim().toLongOrNull() ?: 0L
            }
        }
    }

    private fun save() {
        prefs.edit().putString("following", artists.joinToString("\n") { "$it\t${seen[it] ?: 0L}" }).apply()
    }

    fun isFollowing(tag: String) = tag in artists

    fun follow(tag: String) {
        if (tag.isBlank() || tag in artists) return
        artists.add(tag)
        seen[tag] = 0L          // the first refresh sets this to the newest post, so only later ones count as new
        save()
    }

    fun unfollow(tag: String) {
        if (artists.remove(tag)) { seen.remove(tag); latest.remove(tag); save() }
    }

    fun toggle(tag: String): Boolean {
        return if (isFollowing(tag)) { unfollow(tag); false } else { follow(tag); true }
    }

    /** Posts of [tag] that came after the newest one you have seen. */
    fun newOf(tag: String): List<Post> {
        val mark = seen[tag] ?: return emptyList()
        if (mark == 0L) return emptyList()
        return latest[tag].orEmpty().filter { it.id > mark && it.usable && AppSettings.allows(it.rating) }
    }

    fun newCount() = artists.sumOf { newOf(it).size }

    /** Everything new, newest first. */
    fun allNew(): List<Post> = artists.flatMap { newOf(it) }.distinctBy { it.id }.sortedByDescending { it.id }

    /** The latest posts of all followed artists together, newest first. */
    fun allLatest(): List<Post> = artists.flatMap { latest[it].orEmpty() }
        .filter { it.usable && AppSettings.allows(it.rating) }.distinctBy { it.id }.sortedByDescending { it.id }

    fun markSeen(tag: String) {
        val top = latest[tag].orEmpty().maxOfOrNull { it.id } ?: return
        if (top > (seen[tag] ?: 0L)) { seen[tag] = top; save() }
    }

    fun markAllSeen() { artists.toList().forEach { markSeen(it) } }

    /** Fetches the newest posts of every followed artist. */
    suspend fun refresh() {
        if (artists.isEmpty() || loading) return
        loading = true
        failed = false
        try {
            val tags = artists.toList()
            val got = coroutineScope {
                tags.chunked(5).flatMap { group ->
                    group.map { t -> async { t to runCatching { DanbooruApi.posts(t, 1, 12) } } }.awaitAll()
                }
            }
            var anyFailed = false
            var changed = false
            got.forEach { (t, r) ->
                val posts = r.getOrNull()
                if (posts == null) { anyFailed = true; return@forEach }
                if (t !in artists) return@forEach
                latest[t] = posts
                if ((seen[t] ?: 0L) == 0L) { seen[t] = posts.maxOfOrNull { it.id } ?: 0L; changed = true }
            }
            if (changed) save()
            failed = anyFailed
        } catch (e: CancellationException) {
            throw e
        } finally {
            loading = false
        }
    }
}
