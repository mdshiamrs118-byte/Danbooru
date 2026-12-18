package com.rs118.danbooru

import kotlinx.coroutines.CompletableDeferred
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Saved images. A post's data (tags, info) is always kept inside the app. Its image is either inside
 * the app, or only in the phone gallery (Pictures/Danbooru) so it is not stored twice. See [SavedFiles].
 */
object Library {
    private lateinit var app: Context
    private lateinit var dir: File
    private lateinit var store: SavedFiles
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val files = mutableStateMapOf<Long, File>()       // images inside the app
    private val inGallery = mutableStateMapOf<Long, String>() // gallery refs
    private val missing = mutableStateMapOf<Long, Boolean>()  // gallery pictures that were deleted or can't be read
    private val forceGallery = HashSet<Long>()
    /** Where the next download of a post must go, when not the default: "phone" or "cloud". */
    private val forceDest = HashMap<Long, String>()
    private val fileLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    data class Usage(val appImages: Int = 0, val appBytes: Long = 0, val galleryOnly: Int = 0, val missing: Int = 0)
    var usage by mutableStateOf(Usage())
        private set
    var cleaning by mutableStateOf(false)
        private set
    /** False for the first moment after opening, while saved posts are still being read. */
    var loaded by mutableStateOf(false)
        private set
    private val ready = CompletableDeferred<Unit>()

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
        val leftover = Downloads.init(app)
        Downloads.retryHandler = { p -> enqueue(p) { ok -> if (ok) Interests.likesChanged() else if (!Downloads.quiet) toast("Download failed") } }
        dir = File(app.filesDir, "saved").apply { mkdirs() }
        store = SavedFiles(dir, PhoneGallery(app))
        // reading every saved post takes a while with a big library, so it happens in the background
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { readSaved() }
                for (item in found) {
                    item.file?.let { files[item.post.id] = it }
                    item.ref?.let { inGallery[item.post.id] = it }
                }
                posts.addAll(found.map { it.post })
            } finally {
                loaded = true
                ready.complete(Unit)
            }
            refresh()
            // downloads that were still waiting when the app was closed continue now
            leftover.filter { !isSaved(it.id) }.forEach { p ->
                enqueue(p) { ok -> if (ok) Interests.likesChanged() }
            }
        }
    }

    private class Found(val post: Post, val file: File?, val ref: String?)

    private fun readSaved(): List<Found> =
        dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .map { it to it.lastModified() }.sortedByDescending { it.second }
            .mapNotNull { (meta, _) ->
                val p = runCatching { json.decodeFromString<Post>(meta.readText()) }.getOrNull() ?: return@mapNotNull null
                val img = store.image(p.id)
                val ref = store.ref(p.id)
                if (img == null && ref == null) null else Found(p, img, ref)
            }

    /** Waits until the saved posts have been read. */
    suspend fun awaitReady() = ready.await()

    private fun whenReady(action: () -> Unit) {
        if (ready.isCompleted) action() else scope.launch { ready.await(); action() }
    }

    /** What to show for a saved post: the app copy, else the gallery copy, else null (load it online). */
    fun local(id: Long): Any? = files[id] ?: inGallery[id]?.takeIf { missing[id] != true }?.let { Uri.parse(it) }

    /** The still picture to show for [p] in lists and pages (a video's file can't be shown as one). */
    fun picture(p: Post, online: String?): Any? =
        if (p.isVideo) store.thumb(p.id).takeIf { it.exists() } ?: p.gridUrl else local(p.id) ?: online

    fun isInGallery(id: Long): Boolean = inGallery[id] != null && missing[id] != true

    /** Checks every gallery file. Only for opening the app, the storage section and after a clean-up. */
    fun refresh() {
        scope.launch {
            ready.await()
            val refs = inGallery.toMap()
            val gone = unreadable(refs)
            missing.clear()
            gone.forEach { missing[it] = true }
            updateUsage()
        }
    }

    /** Checks the gallery file of one post (it may have been deleted since the app opened). */
    fun check(id: Long) {
        scope.launch {
            ready.await()
            val ref = inGallery[id] ?: return@launch
            if (id in unreadable(mapOf(id to ref))) missing[id] = true else missing.remove(id)
            updateUsage()
        }
    }

    /** The posts of [refs] whose gallery file can't be read, after looking for moved ones by name. */
    private suspend fun unreadable(refs: Map<Long, String>): Set<Long> {
        val broken = withContext(Dispatchers.IO) { refs.filter { (id, ref) -> !store.usable(id, ref) }.keys }
        if (broken.isEmpty()) return emptySet()
        // after a restore the same file may sit at another address
        val found = fileLock.withLock { withContext(Dispatchers.IO) { broken.filter { store.relink(it) }.toSet() } }
        found.forEach { id -> store.ref(id)?.let { inGallery[id] = it } }
        return broken - found
    }

    /** Recounts the storage numbers without opening any gallery file. */
    private suspend fun updateUsage() {
        val (count, bytes) = withContext(Dispatchers.IO) { store.usage() }
        usage = Usage(
            appImages = count,
            appBytes = bytes,
            galleryOnly = posts.count { files[it.id] == null && isInGallery(it.id) },
            missing = posts.count { files[it.id] == null && !isInGallery(it.id) },
        )
    }

    /** Reads again where the image of [id] lives. */
    private fun reload(id: Long) {
        val img = store.image(id)
        val ref = store.ref(id)
        if (img != null) files[id] = img else files.remove(id)
        if (ref != null) inGallery[id] = ref else inGallery.remove(id)
        missing.remove(id)
    }

    /** "Save to gallery" for an already saved post. The app copy is dropped once the gallery has it. */
    fun saveToGallery(p: Post) = whenReady { GalleryPermission.then(app) { copyToGallery(p) } }

    private fun copyToGallery(p: Post) {
        if (files[p.id] == null) {
            // nothing left inside the app to copy: download it again, straight to the gallery
            forceGallery.add(p.id)
            val added = enqueue(p) { ok -> if (ok && isInGallery(p.id)) popup("Saved to gallery") else toast("Couldn't save to gallery") }
            if (!added) popup("Already in downloads")
            return
        }
        scope.launch {
            val ok = fileLock.withLock { withContext(Dispatchers.IO) { store.moveToGallery(p.id) } }
            reload(p.id)
            updateUsage()
            if (ok) popup("Saved to gallery") else toast("Couldn't save to gallery")
        }
    }

    /** Removes app copies that the gallery already has, and leftovers of unfinished downloads. */
    fun cleanUp() {
        if (cleaning || !loaded) return
        cleaning = true
        scope.launch {
            try {
                val result = fileLock.withLock {
                    val busy = Downloads.tasks.map { it.post.id }.toSet()
                    withContext(Dispatchers.IO) { store.cleanUp(busy) }
                }
                posts.forEach { reload(it.id) }
                refresh()
                popup(
                    if (result.removed == 0) "Nothing to clean up"
                    else "Removed ${result.removed} files, freed ${formatBytes(result.freed)}"
                )
            } finally {
                cleaning = false
            }
        }
    }

    fun toast(msg: String) = Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()

    /** [dest]: null = the default, "phone" = only on this phone, "cloud" = only in the cloud. */
    fun save(p: Post, dest: String? = null) {
        if (dest == "cloud" && !Cloud.ready) { toast("Turn on cloud storage first"); return }
        if (dest != null) forceDest[p.id] = dest else forceDest.remove(p.id)
        whenReady { GalleryPermission.then(app, AppSettings.galleryCopy && !isSaved(p.id) && dest != "cloud") { download(p) } }
    }

    private fun download(p: Post) {
        if (isSaved(p.id) && forceDest[p.id] != "cloud") { popup("Already downloaded"); forceDest.remove(p.id); return }
        if (url(p) == null) { toast("No file link for this post"); return }
        val added = enqueue(p) { ok ->
            if (ok) {
                Interests.likesChanged()
                popup(if (p.isVideo) "Video downloaded!" else "Image downloaded!")
            } else if (!Downloads.quiet) toast("Download failed")
        }
        if (!added) popup("Already in downloads")
    }

    /** Queues the ones not saved yet, with a single popup when the last of them is finished. */
    fun saveAll(list: List<Post>) = whenReady { GalleryPermission.then(app, AppSettings.galleryCopy) { downloadAll(list) } }

    private fun downloadAll(list: List<Post>) {
        val todo = list.filter { !isSaved(it.id) && Downloads.task(it.id) == null }
        if (todo.isEmpty()) {
            popup(if (list.all { isSaved(it.id) }) "Already downloaded" else "Already in downloads")
            return
        }
        val skipped = list.size - todo.size
        popup("${mediaCount(todo)} downloading" + if (skipped > 0) ", $skipped skipped" else "")
        var left = todo.size
        val done = ArrayList<Post>()
        todo.forEach { p ->
            enqueue(p) { success ->
                if (success) done.add(p)
                if (--left == 0) {
                    val failed = todo.size - done.size
                    if (done.isNotEmpty()) Interests.likesChanged()
                    popup(if (failed == 0) "${mediaCount(done)} downloaded!" else "${mediaCount(done)} downloaded, $failed failed")
                }
            }
        }
    }

    // the post's file size only describes the original file
    private fun enqueue(p: Post, finished: (Boolean) -> Unit): Boolean {
        val added = Downloads.add(p, if (p.fileUrl != null) p.fileSize else 0) { ok ->
            if (ok) com.rs118.danbooru.tasker.TaskerEvents.fire("download", "finish", p)
            finished(ok)
        }
        if (added) com.rs118.danbooru.tasker.TaskerEvents.fire("download", "start", p)
        return added
    }

    private fun url(p: Post) = p.downloadUrl

    private fun isSaved(id: Long) = posts.any { it.id == id }

    /** Downloads one post; run by the queue. */
    private suspend fun fetch(p: Post, onProgress: (Long, Long) -> Unit): Boolean {
        val url = url(p)
        val ext = p.downloadExt
        val part = store.part(p.id)
        val dest = forceDest.remove(p.id)
        val toGallery = forceGallery.remove(p.id) || (AppSettings.galleryCopy && dest != "cloud")
        val cloudOnly = dest == "cloud" || (dest == null && Cloud.cloudOnly)
        try {
            if (url == null) return false
            DanbooruApi.download(url, part, if (url == p.fileUrl) p.fileSize else 0, onProgress)
            if (p.isVideo) p.gridUrl?.let { still ->
                try {
                    DanbooruApi.download(still, store.thumb(p.id))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    store.thumb(p.id).delete()     // the video is still saved
                }
            }
            if (cloudOnly) {
                // goes only to the cloud: nothing is kept on the phone
                val sent = withContext(Dispatchers.IO) { Cloud.uploadDirect(part, "post-${p.id}.$ext", p.isVideo) }
                if (sent) {
                    part.delete()
                    store.thumb(p.id).delete()
                    return true
                }
                toast("Cloud upload failed, saved on the phone instead: ${Cloud.lastError}")
            }
            if (dest == null && Cloud.ready) withContext(Dispatchers.IO) { Cloud.enqueue(part, "post-${p.id}.$ext", p.isVideo, start = false) }
            fileLock.withLock {
                withContext(Dispatchers.IO) {
                    val img = File(dir, "${p.id}.$ext")
                    img.delete()
                    check(part.renameTo(img))
                    store.meta(p.id).writeText(json.encodeToString(p))
                    // stays inside the app if the gallery copy fails
                    if (toGallery) store.moveToGallery(p.id)
                }
            }
            reload(p.id)
            if (!isSaved(p.id)) posts.add(0, p)
            updateUsage()
            if (dest == null) Cloud.kick()   // only now, so the upload never slows the save
            return true
        } catch (e: CancellationException) {
            part.delete()                 // cancelled: don't leave the half file behind
            store.thumb(p.id).delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            return false
        }
    }

    /** Removes the post from Saved. A copy in the gallery is left alone. */
    fun delete(p: Post) {
        store.delete(p.id)
        files.remove(p.id)
        inGallery.remove(p.id)
        missing.remove(p.id)
        posts.removeAll { it.id == p.id }
        scope.launch { updateUsage() }
        Interests.likesChanged()
    }
}
