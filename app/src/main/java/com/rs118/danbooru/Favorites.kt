package com.rs118.danbooru

import java.util.concurrent.Executors
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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

    // one thread, so writes happen in order and away from the screen thread
    private val writer = Executors.newSingleThreadExecutor()

    private fun save() {
        val snapshot = Cache(owner, all.toList())
        writer.execute {
            runCatching {
                // written aside first, so a half-written file never replaces a good one
                val part = File(file.path + ".part")
                part.writeText(json.encodeToString(snapshot))
                if (!part.renameTo(file)) error("rename failed")
            }
        }
    }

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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** What the server last said (or what you just did), per "user:post". */
    private val state = mutableStateMapOf<String, Boolean>()
    private val busy = HashSet<Long>()
    /** True while a batch is being added. */
    var addingMany by mutableStateOf(false)
        private set

    private fun key(id: Long) = "${Session.userId}:$id"

    fun isFavorite(id: Long): Boolean = Session.loggedIn && (state[key(id)] ?: posts.any { it.id == id })

    /** Asks the server whether [id] is a favorite. */
    suspend fun check(id: Long) {
        if (!Session.loggedIn || id in busy) return
        val k = key(id)
        try {
            val on = DanbooruApi.isFavorite(id, Session.userId)
            if (id !in busy) state[k] = on
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // keep what is known
        }
    }

    fun toggle(post: Post) {
        if (!Session.loggedIn) { Library.toast("Log in to favorite posts"); return }
        if (!busy.add(post.id)) return
        val k = key(post.id)
        val target = !isFavorite(post.id)
        state[k] = target
        scope.launch {
            try {
                DanbooruApi.setFavorite(post.id, target)
                set(post, target)
                Interests.likesChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state[k] = !target
                Library.toast("Couldn't update favorite")
            } finally {
                busy.remove(post.id)
            }
        }
    }

    /** Favorites every post in [list]; ones that already are favorites are left alone. */
    fun addAll(list: List<Post>) {
        if (!Session.loggedIn) { Library.toast("Log in to favorite posts"); return }
        if (addingMany) return
        addingMany = true
        Library.popup("Adding ${mediaCount(list)} to Favorites…")
        scope.launch {
            val added = ArrayList<Post>()
            var failed = 0
            try {
                for (p in list) {
                    if (!busy.add(p.id)) continue
                    try {
                        if (!DanbooruApi.isFavorite(p.id, Session.userId)) {
                            DanbooruApi.setFavorite(p.id, true)
                            set(p, true)
                        }
                        state[key(p.id)] = true
                        added.add(p)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed++
                    } finally {
                        busy.remove(p.id)
                    }
                }
                Interests.likesChanged()
                Library.popup(
                    if (failed == 0) "${mediaCount(added)} added to Favorites" else "${mediaCount(added)} added to Favorites, $failed failed"
                )
            } finally {
                addingMany = false
            }
        }
    }

    /** Called after a favorite was added or removed in the app. */
    fun set(post: Post, on: Boolean) {
        if (!Session.loggedIn) return
        if (owner != Session.userId) { owner = Session.userId; all.clear(); syncedAt = 0 }
        all.removeAll { it.id == post.id }
        if (on) { all.add(0, post); com.rs118.danbooru.tasker.TaskerEvents.fire("favorite", "added", post) }
        while (all.size > MAX) all.removeAt(all.lastIndex)
        save()
    }
}
