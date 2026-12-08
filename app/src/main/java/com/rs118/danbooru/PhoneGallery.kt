package com.rs118.danbooru

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.InputStream

/** Pictures/Danbooru on this phone. */
class PhoneGallery(private val app: Context) : Gallery {

    private val folder: File
        get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Danbooru")

    /** Copies are named "post-ID.ext" (Android adds " (1)" and so on when the name is taken). */
    private fun isCopyOf(name: String, id: Long) =
        name.startsWith("post-$id.") || name.startsWith("post-$id (")

    override fun candidates(id: Long): List<String> {
        if (Build.VERSION.SDK_INT < 29) {
            return folder.listFiles().orEmpty().filter { isCopyOf(it.name, id) }.map { Uri.fromFile(it).toString() }
        }
        val out = ArrayList<String>()
        val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        app.contentResolver.query(
            base,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
            "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
            arrayOf("post-$id%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (isCopyOf(c.getString(1) ?: "", id)) out.add(ContentUris.withAppendedId(base, c.getLong(0)).toString())
            }
        }
        return out
    }

    override fun open(ref: String): InputStream? =
        runCatching { app.contentResolver.openInputStream(Uri.parse(ref)) }.getOrNull()

    override fun add(file: File, id: Long, ext: String): String? {
        val name = "post-$id.$ext"
        val mime = when (ext.lowercase()) {
            "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "avif" -> "image/avif"
            else -> "image/jpeg"
        }
        if (Build.VERSION.SDK_INT < 29) {
            val d = folder.apply { mkdirs() }
            val target = File(d, name)
            file.copyTo(target, overwrite = true)
            return Uri.fromFile(target).toString()
        }
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Danbooru")
        }
        val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return null
        return try {
            app.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            uri.toString()
        } catch (e: Exception) {
            app.contentResolver.delete(uri, null, null)    // don't leave a broken picture behind
            null
        }
    }
}
