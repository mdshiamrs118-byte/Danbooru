package com.rs118.danbooru

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/** Your own named folders of posts. Works for any post, saved or not. Use from the main thread. */
object Collections {
    @Serializable
    data class Folder(val name: String, val posts: List<Post> = emptyList())

    private lateinit var file: File
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val writer = Executors.newSingleThreadExecutor()

    val folders = mutableStateListOf<Folder>()

    /** When not empty, the "Add to collection" window is shown for these posts. */
    var pickFor by mutableStateOf<List<Post>>(emptyList())

    fun init(ctx: Context) {
        if (::file.isInitialized) return
        file = File(ctx.applicationContext.filesDir, "collections.json")
        runCatching { json.decodeFromString(ListSerializer(Folder.serializer()), file.readText()) }
            .getOrNull()?.let { folders.addAll(it) }
    }

    private fun save() {
        val snapshot = folders.toList()
        writer.execute {
            runCatching {
                val part = File(file.path + ".part")
                part.writeText(json.encodeToString(ListSerializer(Folder.serializer()), snapshot))
                if (!part.renameTo(file)) error("rename failed")
            }
        }
    }

    fun find(name: String) = folders.firstOrNull { it.name == name }

    fun contains(name: String, p: Post) = find(name)?.posts?.any { it.id == p.id } == true

    /** Makes an empty collection. Returns false when the name is empty or taken. */
    fun create(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || find(n) != null) return false
        folders.add(Folder(n)); save(); return true
    }

    fun rename(old: String, new: String): Boolean {
        val n = new.trim()
        val i = folders.indexOfFirst { it.name == old }
        if (i < 0 || n.isEmpty() || (n != old && find(n) != null)) return false
        folders[i] = folders[i].copy(name = n); save(); return true
    }

    fun delete(name: String) { folders.removeAll { it.name == name }; save() }

    fun add(name: String, ps: List<Post>) {
        val i = folders.indexOfFirst { it.name == name }
        if (i < 0) return
        val have = folders[i].posts.map { it.id }.toSet()
        val fresh = ps.filter { it.id !in have }
        if (fresh.isEmpty()) return
        folders[i] = folders[i].copy(posts = fresh.reversed() + folders[i].posts); save()
    }

    fun remove(name: String, p: Post) {
        val i = folders.indexOfFirst { it.name == name }
        if (i < 0) return
        folders[i] = folders[i].copy(posts = folders[i].posts.filter { it.id != p.id }); save()
    }

    fun containsAll(name: String, ps: List<Post>) = ps.isNotEmpty() && ps.all { contains(name, it) }

    /** Adds all, or removes all when they are all in already. Returns true when added. */
    fun toggle(name: String, ps: List<Post>): Boolean {
        if (containsAll(name, ps)) { ps.forEach { remove(name, it) }; return false }
        add(name, ps); return true
    }
}
