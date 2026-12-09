package com.rs118.danbooru

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Saves the app's data to a file you choose, and brings it back. */
object Backup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** What is running right now ("Backing up…"), or null. */
    var busy by mutableStateOf<String?>(null)
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("danbooru", Context.MODE_PRIVATE)

    fun create(ctx: Context, to: Uri, parts: Set<BackupPart>) {
        if (busy != null) return
        val app = ctx.applicationContext
        busy = "Backing up…"
        val settings = prefs(app).all.toMap()
        scope.launch {
            try {
                val (n, unread) = withContext(Dispatchers.IO) {
                    // "wt" empties an existing file first
                    val out = app.contentResolver.openOutputStream(to, "wt") ?: error("Can't write there")
                    val saved = File(app.filesDir, "saved")
                    val gallery = if (BackupPart.GALLERY in parts) galleryOnly(app, saved) else emptyList()
                    val unreadable = gallery.count { !it.readable() }
                    BackupFormat.write(out, settings, saved, File(app.filesDir, "favorites.json"), gallery, parts) to unreadable
                }
                Library.popup(
                    "Backup made: " + BackupPart.values().filter { it in parts && it != BackupPart.GALLERY }
                        .joinToString { if (it == BackupPart.SAVED) imageCount(n) else it.label.lowercase() } +
                        (if (BackupPart.GALLERY in parts) " (with gallery files)" else "") +
                        if (unread > 0) ". $unread not found in the gallery, only their details were saved" else ""
                )
            } catch (e: Exception) {
                Library.toast("Backup failed: ${e.message}")
            } finally {
                busy = null
            }
        }
    }

    /** Saved posts whose file is only in the gallery, so the backup can fetch it from there. */
    private fun galleryOnly(app: Context, saved: File): List<BackupFormat.GalleryImage> {
        val phone = PhoneGallery(app)
        val store = SavedFiles(saved, phone)
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        return saved.listFiles().orEmpty().filter { it.extension == "gallery" }.mapNotNull { f ->
            val id = f.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
            if (store.image(id) != null) return@mapNotNull null
            val ref = store.ref(id) ?: return@mapNotNull null
            val post = runCatching { json.decodeFromString<Post>(store.meta(id).readText()) }.getOrNull()
                ?: return@mapNotNull null
            BackupFormat.GalleryImage(id, post.downloadExt) { runCatching { phone.open(ref) }.getOrNull() }
        }
    }

    /** Replaces what the file holds (saved images are added), then restarts the app so everything reloads. */
    fun restore(ctx: Context, from: Uri) {
        if (busy != null) return
        if (Downloads.tasks.isNotEmpty()) { Library.toast("Wait for downloads to finish first"); return }
        val app = ctx.applicationContext
        busy = "Restoring…"
        scope.launch {
            val staging = File(app.cacheDir, "restore")
            try {
                val data = withContext(Dispatchers.IO) {
                    staging.deleteRecursively()
                    val input = app.contentResolver.openInputStream(from) ?: error("Can't open the file")
                    val read = input.use { BackupFormat.read(it, staging) }
                    // the whole file was fine: now put the images in place
                    val saved = File(app.filesDir, "saved").apply { mkdirs() }
                    for ((file, time) in read.saved) {
                        val dest = File(saved, file.name)
                        // a gallery record already here is newer than the one in the backup
                        if (file.extension == "gallery" && dest.exists()) continue
                        file.copyTo(dest, overwrite = true)
                        if (time > 0) dest.setLastModified(time)
                    }
                    // drop app copies of anything the gallery still has, so nothing is stored twice
                    if (BackupPart.SAVED in read.parts) runCatching { SavedFiles(saved, PhoneGallery(app)).cleanUp(emptySet()) }
                    read.favorites?.copyTo(File(app.filesDir, "favorites.json"), overwrite = true)
                    read
                }
                if (Downloads.tasks.isNotEmpty()) error("A download started; try again when it is done")
                // written and restarted without pausing, so nothing can overwrite the restored settings
                val edit = prefs(app).edit()
                prefs(app).all.keys.filter { BackupPart.of(it) in data.parts }
                    .forEach { edit.remove(it) }
                for ((key, v) in data.prefs) {
                    when (v) {
                        is String -> edit.putString(key, v)
                        is Boolean -> edit.putBoolean(key, v)
                        is Int -> edit.putInt(key, v)
                        is Long -> edit.putLong(key, v)
                        is Float -> edit.putFloat(key, v)
                        is Set<*> -> edit.putStringSet(key, v.map { it.toString() }.toSet())
                    }
                }
                check(edit.commit()) { "Could not write the settings" }
                staging.deleteRecursively()
                val what = if (BackupPart.SAVED in data.parts) " ${imageCount(data.imageCount)}" else ""
                Library.toast("Restored$what. Restarting…")
                restart(app)
            } catch (e: Exception) {
                Library.toast("Restore failed: ${e.message}")
            } finally {
                staging.deleteRecursively()
                busy = null
            }
        }
    }

    private fun restart(app: Context) {
        val intent: Intent = app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        app.startActivity(Intent.makeRestartActivityTask(intent.component))
        Runtime.getRuntime().exit(0)
    }
}
