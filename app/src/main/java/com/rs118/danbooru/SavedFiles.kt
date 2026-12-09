package com.rs118.danbooru

import java.io.File
import java.io.InputStream

/** The phone gallery, as far as saved images need it. A "ref" is the address of one gallery picture. */
interface Gallery {
    /** Pictures that may be a copy of post [id]. */
    fun candidates(id: Long): List<String>
    /** Null when the picture is gone or can't be read. */
    fun open(ref: String): InputStream?
    /** Copies [file] into the gallery. Null when that failed. */
    fun add(file: File, id: Long, ext: String): String?
    /** False when [ref] now points to some other file, which can happen on a new phone. */
    fun belongs(ref: String, id: Long): Boolean = true
}

/**
 * The files behind the Saved page. For each post: "id.json" (its data), then the image as "id.ext"
 * inside the app, or "id.gallery" holding the ref of the gallery copy. Downloads in progress are "id.part".
 *
 * An app copy is only ever deleted after an identical gallery copy has been read back.
 */
class SavedFiles(private val dir: File, private val gallery: Gallery) {
    private val otherTypes = setOf("json", "gallery", "part", "thumb")
    // looked up by name, so opening the app does not list the folder once per saved image
    private val imageTypes = listOf("jpg", "png", "gif", "webp", "jpeg", "avif", "bmp", "JPG", "PNG", "mp4", "webm")

    fun meta(id: Long) = File(dir, "$id.json")
    fun part(id: Long) = File(dir, "$id.part")
    /** Still picture of a saved video, so it can be seen offline. */
    fun thumb(id: Long) = File(dir, "$id.thumb")
    private fun record(id: Long) = File(dir, "$id.gallery")

    /** The copy inside the app, if there is one. */
    fun image(id: Long): File? = imageTypes.firstNotNullOfOrNull { ext -> File(dir, "$id.$ext").takeIf { it.exists() } }

    /** Where the gallery copy is, if this post was put there. */
    fun ref(id: Long): String? = record(id).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun exists(ref: String): Boolean =
        runCatching { gallery.open(ref)?.use { it.read(); true } ?: false }.getOrDefault(false)

    /** The gallery file at [ref] can be read and is this post's. */
    fun usable(id: Long, ref: String): Boolean =
        runCatching { gallery.belongs(ref, id) }.getOrDefault(false) && exists(ref)

    /** Looks for post [id] in the gallery by its file name and records where it is. */
    fun relink(id: Long): Boolean {
        val found = runCatching { gallery.candidates(id) }.getOrDefault(emptyList())
            .firstOrNull { usable(id, it) } ?: return false
        record(id).writeText(found)
        return true
    }

    private fun identical(file: File, ref: String): Boolean = runCatching {
        gallery.open(ref)?.use { other ->
            file.inputStream().use { mine -> sameBytes(mine, other) }
        } ?: false
    }.getOrDefault(false)

    private fun sameBytes(a: InputStream, b: InputStream): Boolean {
        val x = ByteArray(16 * 1024)
        val y = ByteArray(16 * 1024)
        while (true) {
            val n = fill(a, x)
            if (n != fill(b, y)) return false
            if (n == 0) return true
            for (i in 0 until n) if (x[i] != y[i]) return false
        }
    }

    private fun fill(s: InputStream, into: ByteArray): Int {
        var got = 0
        while (got < into.size) {
            val n = s.read(into, got, into.size - got)
            if (n < 0) break
            got += n
        }
        return got
    }

    /** A gallery picture with exactly the same content as [file]. */
    private fun findCopy(id: Long, file: File): String? {
        val known = listOfNotNull(ref(id))
        val found = runCatching { gallery.candidates(id) }.getOrDefault(emptyList())
        return (known + found).firstOrNull { identical(file, it) }
    }

    private fun useGalleryCopy(id: Long, file: File, ref: String) {
        record(id).writeText(ref)
        file.delete()
    }

    /**
     * Makes the gallery hold this post and drops the app copy. Reuses an identical picture that is
     * already there. False (and nothing deleted) when the gallery copy could not be made.
     */
    fun moveToGallery(id: Long): Boolean {
        val file = image(id) ?: return false
        val ref = findCopy(id, file)
            ?: runCatching { gallery.add(file, id, file.extension) }.getOrNull()?.takeIf { identical(file, it) }
            ?: return false
        useGalleryCopy(id, file, ref)
        return true
    }

    data class Cleaned(val removed: Int, val freed: Long, val kept: Int)

    /**
     * Deletes app copies that are already in the gallery (nothing new is added to the gallery),
     * plus leftovers of unfinished downloads. Posts in [busy] are not touched.
     */
    fun cleanUp(busy: Set<Long>): Cleaned {
        var removed = 0
        var freed = 0L
        var kept = 0
        for (f in dir.listFiles().orEmpty()) {
            val id = f.nameWithoutExtension.toLongOrNull() ?: continue
            if (id in busy || f.extension == "json") continue
            val size = f.length()
            when {
                // unfinished download, or a file that no saved post points to
                f.extension == "part" || !meta(id).exists() -> if (f.delete()) { removed++; freed += size }
                f.extension == "gallery" || f.extension == "thumb" -> {}
                else -> {
                    val ref = findCopy(id, f)
                    if (ref != null) { useGalleryCopy(id, f, ref); removed++; freed += size } else kept++
                }
            }
        }
        return Cleaned(removed, freed, kept)
    }

    /** Number and total size of the images stored inside the app. */
    fun usage(): Pair<Int, Long> {
        val images = dir.listFiles().orEmpty().filter {
            it.extension !in otherTypes && it.nameWithoutExtension.toLongOrNull()?.let { id -> meta(id).exists() } == true
        }
        return images.size to images.sumOf { it.length() }
    }

    fun delete(id: Long) {
        image(id)?.delete()
        record(id).delete()
        meta(id).delete()
        part(id).delete()
        thumb(id).delete()
    }
}
