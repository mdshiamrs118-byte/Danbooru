package com.rs118.danbooru

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The things a backup can hold; you pick which ones. */
enum class BackupPart(val id: String, val label: String, val detail: String) {
    SAVED("saved", "Saved images and videos", "Files kept in the app, and the list of the ones in your gallery"),
    GALLERY("gallery", "Include files from the gallery", "Copies those files into the backup too. Much bigger file"),
    SETTINGS("settings", "Settings", "Browsing, ratings, slideshow and downloads"),
    RECOMMENDATIONS("recommendations", "Recommendations", "For You tags, switches and the favorites copy"),
    THEMES("themes", "Themes", "Chosen theme and your own themes"),
    HISTORY("history", "Search history", "Your recent searches"),
    ACCOUNT("account", "Account", "Your login. Anyone who gets the file can use your account");

    companion object {
        /** Ticked when the page opens. Gallery files and the login have to be asked for. */
        val defaults: Set<BackupPart> get() = values().toSet() - GALLERY - ACCOUNT

        private val recommendationKeys = setOf("interests", "learn", "explore_chips", "use_saved", "use_favorites", "use_search")

        /** Which part a stored setting belongs to. */
        fun of(key: String): BackupPart = when {
            key.startsWith("reco_") || key in recommendationKeys -> RECOMMENDATIONS
            key == "theme" || key == "themes_custom" -> THEMES
            key == "history" -> HISTORY
            key in BackupFormat.secretKeys -> ACCOUNT
            else -> SETTINGS
        }
    }
}

/**
 * The backup file: a zip with the settings, the favorites cache and the saved images.
 * It does not depend on the package name, so one build can restore another's backup.
 * No Android code in here.
 */
object BackupFormat {
    private const val MARK = "danbooru-backup 1"
    /** The login session: only written or taken when the account is picked. */
    val secretKeys = setOf("cookie", "profile")
    // post data, the file inside the app (picture or video), where its gallery copy is, a video's still
    private val savedName = Regex("""\d+\.(json|jpg|jpeg|png|gif|webp|avif|bmp|JPG|PNG|mp4|webm|gallery|thumb)""")

    /** A saved post whose file is only in the phone gallery; [open] reads it from there. */
    class GalleryImage(val id: Long, val ext: String, val open: () -> InputStream?) {
        fun readable() = runCatching { open()?.use { it.read(); true } ?: false }.getOrDefault(false)
    }

    class Contents(
        val prefs: Map<String, Any>,
        /** Saved-image files, unpacked into the staging folder, with their original times. */
        val saved: List<Pair<File, Long>>,
        val favorites: File?,
        /** What the file holds; everything else is left as it is when restoring. */
        val parts: Set<BackupPart>,
    ) {
        val imageCount get() = saved.map { it.first.nameWithoutExtension }.distinct().size
    }

    /** Returns the number of saved posts written. Files in [gallery] are copied into the backup too. */
    fun write(
        out: OutputStream, prefs: Map<String, Any?>, savedDir: File, favorites: File,
        gallery: List<GalleryImage> = emptyList(),
        parts: Set<BackupPart> = BackupPart.defaults,
    ): Int {
        // when logged out there is no account to save; listing it would log you out on restore
        val held = if ((prefs["cookie"] as? String).isNullOrBlank()) parts - BackupPart.ACCOUNT else parts
        val found = if (BackupPart.SAVED in parts) savedDir.listFiles().orEmpty() else emptyArray<File>()
        val files = found.filter { it.isFile && savedName.matches(it.name) }
        // a post needs its data and a file or gallery record: one still downloading has neither yet
        val posts = files.groupBy { it.nameWithoutExtension }.filterValues { own ->
            own.any { it.extension == "json" } && own.any { it.extension != "json" && it.extension != "thumb" }
        }
        val keep = posts.values.flatten()
        val wanted = if (BackupPart.GALLERY in parts) gallery else emptyList()
        val pulled = wanted.filter { g ->
            val own = posts["${g.id}"] ?: return@filter false
            own.none { it.name == "${g.id}.${g.ext}" } && savedName.matches("${g.id}.${g.ext}") && g.readable()
        }
        val times = keep.map { "${it.name}\t${it.lastModified()}" } + pulled.map { "${it.id}.${it.ext}\t0" }

        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)     // images are compressed already
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            put("backup.txt", MARK.toByteArray())
            put("parts.txt", held.joinToString("\n") { it.id }.toByteArray())
            put("prefs.txt", encode(prefs.filterKeys { BackupPart.of(it) in held }).toByteArray())
            put("times.txt", times.joinToString("\n").toByteArray())
            if (BackupPart.RECOMMENDATIONS in parts && favorites.isFile) put("favorites.json", favorites.readBytes())
            for (f in keep) {
                zip.putNextEntry(ZipEntry("saved/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            for (g in pulled) {
                zip.putNextEntry(ZipEntry("saved/${g.id}.${g.ext}"))
                (g.open() ?: throw IOException("Couldn't read an image from the gallery")).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return posts.size
    }

    /** Unpacks into [staging] and checks the file; nothing of the app is touched here. */
    fun read(input: InputStream, staging: File): Contents {
        val savedDir = File(staging, "saved").apply { mkdirs() }
        var mark: String? = null
        var prefs: Map<String, Any>? = null
        var favorites: File? = null
        var listed: List<String>? = null
        val times = HashMap<String, Long>()
        val files = ArrayList<File>()
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                when {
                    name == "backup.txt" -> mark = zip.readBytes().decodeToString()
                    name == "prefs.txt" -> prefs = decode(zip.readBytes().decodeToString())
                    name == "parts.txt" -> listed = zip.readBytes().decodeToString().split('\n')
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
        // backups made before parts could be picked have no list; they never held the login
        var parts = listed?.let { ids -> BackupPart.values().filter { it.id in ids }.toSet() } ?: BackupPart.defaults
        if ((p["cookie"] as? String).isNullOrBlank()) parts = parts - BackupPart.ACCOUNT
        return Contents(
            p.filterKeys { BackupPart.of(it) in parts },
            files.map { it to (times[it.name] ?: 0L) }, favorites, parts,
        )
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
