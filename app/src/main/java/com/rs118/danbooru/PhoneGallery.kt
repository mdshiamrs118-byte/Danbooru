package com.rs118.danbooru

import android.media.MediaScannerConnection
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.BaseColumns
import android.provider.MediaStore
import java.io.File
import java.io.InputStream

/** Pictures/Danbooru on this phone (videos: Movies/Danbooru). */
class PhoneGallery(private val app: Context) : Gallery {

    private fun isVideo(ext: String) = ext.lowercase() == "mp4" || ext.lowercase() == "webm"

    /** The chosen folder, like "Pictures/Danbooru". */
    private fun relative(video: Boolean): String {
        val f = if (video) AppSettings.videoFolder else AppSettings.pictureFolder
        return if (AppSettings.folderOk(video, f)) AppSettings.cleanFolder(f) else if (video) "Movies/Danbooru" else "Pictures/Danbooru"
    }

    private fun folder(video: Boolean): File = File(Environment.getExternalStorageDirectory(), relative(video))

    private fun collection(video: Boolean): Uri =
        if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    /** Copies are named "post-ID.ext" (Android adds " (1)" and so on when the name is taken). */
    private fun isCopyOf(name: String, id: Long) =
        name.startsWith("post-$id.") || name.startsWith("post-$id (")

    override fun candidates(id: Long): List<String> {
        if (Build.VERSION.SDK_INT < 29) {
            return listOf(false, true).flatMap { listOf(folder(it), File(Environment.getExternalStoragePublicDirectory(if (it) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), "Danbooru")) }
                .distinct().flatMap { it.listFiles().orEmpty().toList() }
                .filter { isCopyOf(it.name, id) }.map { Uri.fromFile(it).toString() }
        }
        val out = ArrayList<String>()
        for (video in listOf(false, true)) {
            val base = collection(video)
            app.contentResolver.query(
                base,
                arrayOf(BaseColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf("post-$id%"),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    if (isCopyOf(c.getString(1) ?: "", id)) out.add(ContentUris.withAppendedId(base, c.getLong(0)).toString())
                }
            }
        }
        return out
    }

    override fun belongs(ref: String, id: Long): Boolean = runCatching {
        val uri = Uri.parse(ref)
        if (uri.scheme == "file") isCopyOf(uri.lastPathSegment.orEmpty(), id)
        else app.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> c.moveToNext() && isCopyOf(c.getString(0).orEmpty(), id) } ?: false
    }.getOrDefault(false)

    override fun open(ref: String): InputStream? =
        runCatching { app.contentResolver.openInputStream(Uri.parse(ref)) }.getOrNull()

    override fun add(file: File, id: Long, ext: String): String? = addTo(file, id, ext, "")

    /** Like [add], but into a folder inside Pictures/Danbooru (or Movies/Danbooru). */
    fun addTo(file: File, id: Long, ext: String, sub: String): String? {
        val extra = if (sub.isEmpty()) "" else "/" + sub
        val name = "post-$id.$ext"
        val video = isVideo(ext)
        val mime = when (ext.lowercase()) {
            "mp4" -> "video/mp4"; "webm" -> "video/webm"
            "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "avif" -> "image/avif"
            else -> "image/jpeg"
        }
        if (Build.VERSION.SDK_INT < 29) {
            val d = File(folder(video), sub).apply { mkdirs() }
            val target = File(d, name)
            file.copyTo(target, overwrite = true)
            // tells the gallery app about the new file
            MediaScannerConnection.scanFile(app, arrayOf(target.path), arrayOf(mime), null)
            return Uri.fromFile(target).toString()
        }
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative(video) + extra)
        }
        val uri = app.contentResolver.insert(collection(video), v) ?: return null
        return try {
            app.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            uri.toString()
        } catch (e: Exception) {
            app.contentResolver.delete(uri, null, null)    // don't leave a broken file behind
            null
        }
    }
}
