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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Your own named folders of posts. Works for any post, saved or not. Use from the main thread. */
object Collections {
    @Serializable
    data class Folder(val name: String, val posts: List<Post> = emptyList(), val exported: List<Long> = emptyList())

    private lateinit var file: File
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val writer = Executors.newSingleThreadExecutor()

    val folders = mutableStateListOf<Folder>()

    /** When not empty, the "Add to collection" window is shown for these posts. */
    var pickFor by mutableStateOf<List<Post>>(emptyList())

    fun init(ctx: Context) {
        if (::file.isInitialized) return
        app = ctx.applicationContext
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val working = HashSet<Pair<String, Long>>()
    private lateinit var app: Context

    /** A folder name that is safe to use as a directory name. */
    private fun dirName(n: String) = n.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trim('.').ifEmpty { "Collection" }

    /** Saves a copy of each post into Pictures/Danbooru/<collection> (Movies/Danbooru/<collection> for videos). */
    private fun export(name: String, ps: List<Post>) {
        val todo = ps.filter { p -> find(name)?.exported?.contains(p.id) != true && p.downloadUrl != null && (name to p.id) !in working }
        if (todo.isEmpty()) return
        GalleryPermission.then(app) {
            todo.forEach { p ->
                val key = name to p.id
                if (!working.add(key)) return@forEach
                scope.launch {
                    val tmp = File(app.cacheDir, "collect-${p.id}.part")
                    val ok = try {
                        DanbooruApi.download(p.downloadUrl!!, tmp, 0)
                        if (Cloud.ready) withContext(Dispatchers.IO) { Cloud.enqueue(tmp, "post-${p.id}.${p.downloadExt}", p.isVideo, dirName(name)) }
                        withContext(Dispatchers.IO) { PhoneGallery(app).addTo(tmp, p.id, p.downloadExt, dirName(name)) } != null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    } finally {
                        tmp.delete()
                        working.remove(key)
                    }
                    if (ok) {
                        val i = folders.indexOfFirst { it.name == name }
                        if (i >= 0) { folders[i] = folders[i].copy(exported = folders[i].exported + p.id); save() }
                    } else Library.toast("Couldn't save #${p.id} to storage")
                }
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
        export(name, fresh)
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
