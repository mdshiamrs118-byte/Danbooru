package com.example.danbooru

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** A local copy of your newest Danbooru favorites, used by For You. Use from the main thread. */
object Favorites {
    private const val MAX = 200
    private const val STALE_MS = 10 * 60 * 1000L
    private lateinit var file: File
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @kotlinx.serialization.Serializable
    private data class Cache(val userId: Long = 0, val posts: List<Post> = emptyList())

    private var owner = 0L
    private var syncedAt = 0L
    private val all = mutableStateListOf<Post>()

    /** Newest first. Empty when logged out or when the copy belongs to another account. */
    val posts: List<Post> get() = if (Session.loggedIn && Session.userId == owner) all else emptyList()

    fun init(ctx: Context) {
        if (::file.isInitialized) return
        file = File(ctx.applicationContext.filesDir, "favorites.json")
        runCatching { json.decodeFromString<Cache>(file.readText()) }.getOrNull()?.let {
            owner = it.userId
            all.addAll(it.posts)
        }
    }

    private fun save() { runCatching { file.writeText(json.encodeToString(Cache(owner, all.toList()))) } }

    /**
     * Loads the list from Danbooru if it is old. Keeps the last copy when the network fails.
     * Returns false only when loading failed.
     */
    suspend fun sync(force: Boolean = false): Boolean {
        val name = Session.name?.replace(' ', '_') ?: return true
        if (!Session.loggedIn) return true
        val user = Session.userId
        val now = System.currentTimeMillis()
        if (!force && user == owner && now - syncedAt < STALE_MS) return true
        try {
            val got = ArrayList<Post>()
            for (page in 1..2) {
                val r = DanbooruApi.posts("ordfav:$name", page, MAX / 2)
                got.addAll(r)
                if (r.isEmpty()) break
            }
            owner = user
            all.clear()
            all.addAll(got.distinctBy { it.id })
            syncedAt = now
            save()
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false      // offline or server error: the old copy stays
        }
    }

    /** Called after a favorite was added or removed in the app. */
    fun set(post: Post, on: Boolean) {
        if (!Session.loggedIn) return
        if (owner != Session.userId) { owner = Session.userId; all.clear(); syncedAt = 0 }
        all.removeAll { it.id == post.id }
        if (on) all.add(0, post)
        while (all.size > MAX) all.removeAt(all.lastIndex)
        save()
    }
}
