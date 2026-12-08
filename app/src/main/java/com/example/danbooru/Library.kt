package com.example.danbooru

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Saved images. Each save keeps the image file and the post's data (tags, info) inside the app,
 * so saved posts open fully offline. A copy is also put in the phone gallery (Pictures/Danbooru).
 */
object Library {
    private lateinit var app: Context
    private lateinit var dir: File
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val files = HashMap<Long, File>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val posts = mutableStateListOf<Post>()

    /** The popup at the top of the screen. [id] changes every time, so the same text can show again. */
    data class Notice(val id: Int, val text: String)
    var notice by mutableStateOf<Notice?>(null)
        private set
    private var noticeCount = 0

    fun popup(text: String) { notice = Notice(++noticeCount, text) }
    fun dismissPopup() { notice = null }

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        app = ctx.applicationContext
        Downloads.worker = ::fetch
        dir = File(app.filesDir, "saved").apply { mkdirs() }
        val metas = dir.listFiles { f -> f.extension == "json" }.orEmpty().sortedByDescending { it.lastModified() }
        for (m in metas) {
            val p = runCatching { json.decodeFromString<Post>(m.readText()) }.getOrNull() ?: continue
            val img = dir.listFiles { f -> f.name.startsWith("${p.id}.") && f.extension != "json" }
                ?.firstOrNull() ?: continue
            files[p.id] = img
            posts.add(p)
        }
    }

    fun file(id: Long): File? = files[id]

    fun toast(msg: String) = Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()

    fun save(p: Post) {
        if (files.containsKey(p.id)) { popup("Already downloaded"); return }
        if (url(p) == null) { toast("No file link for this post"); return }
        val added = enqueue(p) { ok ->
            if (ok) {
                Interests.likesChanged()
                popup("Image downloaded!")
            } else toast("Download failed")
        }
        if (!added) popup("Already in downloads")
    }

    /** Queues the ones not saved yet, with a single popup when the last of them is finished. */
    fun saveAll(list: List<Post>) {
        val todo = list.filter { !files.containsKey(it.id) && Downloads.task(it.id) == null }
        if (todo.isEmpty()) {
            popup(if (list.all { files.containsKey(it.id) }) "Already downloaded" else "Already in downloads")
            return
        }
        val skipped = list.size - todo.size
        popup("${imageCount(todo.size)} downloading" + if (skipped > 0) ", $skipped skipped" else "")
        var left = todo.size
        var ok = 0
        todo.forEach { p ->
            enqueue(p) { success ->
                if (success) ok++
                if (--left == 0) {
                    val failed = todo.size - ok
                    if (ok > 0) Interests.likesChanged()
                    popup(if (failed == 0) "${imageCount(ok)} downloaded!" else "${imageCount(ok)} downloaded, $failed failed")
                }
            }
        }
    }

    // the post's file size only describes the original file
    private fun enqueue(p: Post, finished: (Boolean) -> Unit) =
        Downloads.add(p, if (p.fileUrl != null) p.fileSize else 0, finished)

    private fun url(p: Post) = p.fileUrl ?: p.largeUrl

    /** Downloads one post; run by the queue. */
    private suspend fun fetch(p: Post, onProgress: (Long, Long) -> Unit): Boolean {
        val url = url(p)
        val ext = p.ext.ifBlank { "jpg" }
        val img = File(dir, "${p.id}.$ext")
        try {
            if (url == null) return false
            DanbooruApi.download(url, img, if (url == p.fileUrl) p.fileSize else 0, onProgress)
            File(dir, "${p.id}.json").writeText(json.encodeToString(p))
            if (AppSettings.galleryCopy) withContext(Dispatchers.IO) { runCatching { exportToGallery(img, "post-${p.id}.$ext", ext) } }
            files[p.id] = img
            posts.add(0, p)
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            img.delete()
            return false
        }
    }

    fun delete(p: Post) {
        files.remove(p.id)?.delete()
        File(dir, "${p.id}.json").delete()
        posts.removeAll { it.id == p.id }
        Interests.likesChanged()
    }

    private fun exportToGallery(file: File, name: String, ext: String) {
        val mime = when (ext.lowercase()) {
            "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "avif" -> "image/avif"
            else -> "image/jpeg"
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Danbooru")
            }
            val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return
            app.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        } else {
            val d = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Danbooru")
            d.mkdirs()
            file.copyTo(File(d, name), overwrite = true)
        }
    }
}
