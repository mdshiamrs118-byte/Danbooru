package com.example.danbooru

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The backup file: a zip with the settings, the favorites cache and the saved images.
 * It does not depend on the package name, so one build can restore another's backup.
 * No Android code in here.
 */
object BackupFormat {
    private const val MARK = "danbooru-backup 1"
    /** The login session is never written to a backup or taken from one. */
    val secretKeys = setOf("cookie", "profile")
    private val savedName = Regex("""\d+\.(json|jpg|jpeg|png|gif|webp|avif)""")

    class Contents(
        val prefs: Map<String, Any>,
        /** Saved-image files, unpacked into the staging folder, with their original times. */
        val saved: List<Pair<File, Long>>,
        val favorites: File?,
    ) {
        val imageCount get() = saved.count { it.first.extension != "json" }
    }

    /** Returns the number of saved images written. */
    fun write(out: OutputStream, prefs: Map<String, Any?>, savedDir: File, favorites: File): Int {
        val files = savedDir.listFiles().orEmpty().filter { it.isFile && savedName.matches(it.name) }
        // only complete pairs: an image still downloading has no data file yet
        val ids = files.filter { it.extension == "json" }.map { it.nameWithoutExtension }.toSet()
        val images = files.filter { it.extension != "json" && it.nameWithoutExtension in ids }
        val keep = images + images.map { File(savedDir, it.nameWithoutExtension + ".json") }

        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)     // images are compressed already
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            put("backup.txt", MARK.toByteArray())
            put("prefs.txt", encode(prefs.filterKeys { it !in secretKeys }).toByteArray())
            put("times.txt", keep.joinToString("\n") { "${it.name}\t${it.lastModified()}" }.toByteArray())
            if (favorites.isFile) put("favorites.json", favorites.readBytes())
            for (f in keep) {
                zip.putNextEntry(ZipEntry("saved/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return images.size
    }

    /** Unpacks into [staging] and checks the file; nothing of the app is touched here. */
    fun read(input: InputStream, staging: File): Contents {
        val savedDir = File(staging, "saved").apply { mkdirs() }
        var mark: String? = null
        var prefs: Map<String, Any>? = null
        var favorites: File? = null
        val times = HashMap<String, Long>()
        val files = ArrayList<File>()
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                when {
                    name == "backup.txt" -> mark = zip.readBytes().decodeToString()
                    name == "prefs.txt" -> prefs = decode(zip.readBytes().decodeToString())
                    name == "times.txt" -> zip.readBytes().decodeToString().lineSequence().forEach {
                        val at = it.substringAfter('\t', "").toLongOrNull()
                        if (at != null) times[it.substringBefore('\t')] = at
                    }
                    name == "favorites.json" -> favorites = File(staging, name).also { f -> f.outputStream().use { zip.copyTo(it) } }
                    // only plain file names, so an entry cannot write outside the folder
                    name.startsWith("saved/") && savedName.matches(name.removePrefix("saved/")) -> {
                        val f = File(savedDir, name.removePrefix("saved/"))
                        f.outputStream().use { zip.copyTo(it) }
                        files.add(f)
                    }
                }
            }
        }
        val p = prefs
        if (mark != MARK || p == null) throw IOException("Not a Danbooru backup file")
        // a file cut short would be missing some of the entries listed in times.txt
        if (!files.map { it.name }.containsAll(times.keys)) throw IOException("The backup file is incomplete")
        return Contents(p.filterKeys { it !in secretKeys }, files.map { it to (times[it.name] ?: 0L) }, favorites)
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private fun unesc(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                i++
                out.append(when (s[i]) { 't' -> '\t'; 'n' -> '\n'; 'r' -> '\r'; else -> s[i] })
            } else out.append(s[i])
            i++
        }
        return out.toString()
    }

    /** One setting per line: type, key, value(s), separated by tabs. */
    fun encode(prefs: Map<String, Any?>): String = prefs.entries.mapNotNull { (key, v) ->
        val (type, values) = when (v) {
            is String -> "s" to listOf(v)
            is Boolean -> "b" to listOf(v.toString())
            is Int -> "i" to listOf(v.toString())
            is Long -> "l" to listOf(v.toString())
            is Float -> "f" to listOf(v.toString())
            is Set<*> -> "S" to v.map { it.toString() }
            else -> return@mapNotNull null
        }
        (listOf(type, esc(key)) + values.map(::esc)).joinToString("\t")
    }.joinToString("\n")

    fun decode(text: String): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for (line in text.split('\n')) {
            val x = line.split('\t')
            if (x.size < 2) continue
            val first = x.getOrNull(2)?.let(::unesc)
            val value: Any? = when (x[0]) {
                "s" -> first
                "b" -> first?.toBooleanStrictOrNull()
                "i" -> first?.toIntOrNull()
                "l" -> first?.toLongOrNull()
                "f" -> first?.toFloatOrNull()
                "S" -> x.drop(2).map(::unesc).toSet()
                else -> null
            }
            if (value != null) out[unesc(x[1])] = value
        }
        return out
    }
}
