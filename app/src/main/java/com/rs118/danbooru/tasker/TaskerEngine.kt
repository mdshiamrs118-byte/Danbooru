package com.rs118.danbooru.tasker

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.rs118.danbooru.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.InputStream

/** Finds the posts a Tasker action asked for, puts their pictures in Pictures/DanbooruTasker and reports the paths. */
object TaskerEngine {
    class Result(val ok: Boolean, val vars: Map<String, String>)

    private class Made(val post: Post, val path: String, val uri: String) {
        var w = 0
        var h = 0
    }

    private const val BUDGET_MS = 9_000L   // a broadcast must finish quickly or Android stops the app

    suspend fun run(app: Context, p: TaskerParams, budgetMs: Long = BUDGET_MS): Result {
        AppSettings.init(app); Session.init(app); Blocklist.init(app)
        if (!AppSettings.tasker) return fail("Tasker plug-in is off. Turn it on in Danbooru > Settings.")
        val made = ArrayList<Made>()
        val errors = ArrayList<String>()
        var picked: List<Post> = emptyList()
        return try {
            withTimeoutOrNull(budgetMs) {
                if (p.clean) cleanOld(app)
                picked = pickPosts(app, p)
                coroutineScope {
                    picked.mapIndexed { i, post ->
                        async(Dispatchers.IO) {
                            try {
                                val m = publish(app, post, p.size, p.name, i + 1, picked.size)
                                synchronized(made) { made.add(m) }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                synchronized(errors) { errors.add("post ${post.id}: ${e.message ?: e.javaClass.simpleName}") }
                            }
                        }
                    }.awaitAll()
                }
            }
            // keep the order the posts were picked in
            val list = synchronized(made) { made.sortedBy { m -> picked.indexOfFirst { it.id == m.post.id } } }
            remember(app, list)
            when {
                list.isNotEmpty() -> success(list)
                picked.isEmpty() -> fail("No matching pictures found.")
                else -> fail(synchronized(errors) { errors.firstOrNull() } ?: "The pictures could not be downloaded in time.")
            }
        } catch (e: Exception) {
            fail(e.message ?: e.javaClass.simpleName)
        }
    }

    // ---- choosing posts -------------------------------------------------

    private suspend fun pickPosts(app: Context, p: TaskerParams): List<Post> {
        val n = if (p.pick == "range") (p.toN - p.fromN + 1).coerceAtMost(20) else p.countN
        fun ok(x: Post) = x.usable && AppSettings.allows(x.rating) && (p.videos || !x.isVideo)
        if (p.source == "saved") {
            Library.init(app)
            withTimeoutOrNull(4_000) { Library.awaitReady() }
            val all = Library.posts.toList().filter(::ok)
            return when (p.pick) {
                "first" -> all.take(n)
                "last" -> all.takeLast(n)
                "range" -> all.drop(p.fromN - 1).take(n)
                else -> all.shuffled().take(n)
            }
        }
        val base: String = when (p.source) {
            "favorites" -> {
                val name = Session.profile?.str("name") ?: error("Log in to the app first to use favorites.")
                "ordfav:$name"
            }
            "foryou" -> {
                Interests.init(app)
                val t = Interests.visible().filter { !Blocklist.has(it.tag) }
                val weighted = t.shuffled().sortedByDescending { Interests.weight(it) * Math.random() }.take(2).map { it.tag }
                weighted.joinToString(" ")
            }
            "home" -> ""
            else -> asPostQuery(p.tags).also { if (it.isBlank()) error("Add at least one tag.") }
        }
        val q = withRatings(base, AppSettings.ratings)
        val lim = 100
        suspend fun window(query: String, start: Int, count: Int): List<Post> {
            val out = ArrayList<Post>()
            var page = start / lim + 1
            var skip = start % lim
            while (out.size < count && page <= 20) {
                val got = DanbooruApi.posts(query, page, lim)
                if (got.isEmpty()) break
                out.addAll(got.drop(skip)); skip = 0; page++
            }
            return out.take(count)
        }
        val raw: List<Post> = when (p.pick) {
            "first" -> window(q, 0, n * 2)
            "range" -> window(q, p.fromN - 1, n)
            "last" -> when (p.source) {
                "favorites" -> {
                    val total = Session.profile?.str("favorite_count")?.toIntOrNull() ?: error("Open the app once so it knows your favorite count.")
                    window(q, (total - n * 2).coerceAtLeast(0), n * 2).reversed()
                }
                else -> window("$q order:id".trim(), 0, n * 2)
            }
            else -> randomPosts(q, p.source, n)
        }
        val shown = raw.filter(::ok)
        return shown.take(n)
    }

    private suspend fun randomPosts(q: String, source: String, n: Int): List<Post> {
        val want = (n * 4).coerceIn(8, 100)
        if (source != "favorites") {
            // the server shuffles; guests have a 2-tag limit, then we shuffle what we get instead
            runCatching { DanbooruApi.posts("$q order:random".trim(), 1, want) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it.shuffled() }
            return DanbooruApi.posts(q, 1, 100).shuffled()
        }
        val total = Session.profile?.str("favorite_count")?.toIntOrNull() ?: 100
        val pages = ((total + 99) / 100).coerceIn(1, 10)
        return DanbooruApi.posts(q, (1..pages).random(), 100).shuffled()
    }

    // ---- saving the pictures --------------------------------------------

    private suspend fun publish(app: Context, post: Post, size: String, rename: String, n: Int, total: Int): Made = withContext(Dispatchers.IO) {
        val video = post.isVideo
        // the wanted address first; the others are tried if it can't be downloaded
        val urls = when {
            video || size == "original" -> listOf(post.downloadUrl, post.largeUrl, post.gridUrl)
            size == "tiny" -> listOf(variant(post, "180x180"), post.previewUrl, variant(post, "360x360"), post.largeUrl, post.downloadUrl)
            size == "preview" -> listOf(variant(post, "360x360"), variant(post, "720x720"), post.previewUrl, post.largeUrl, post.downloadUrl)
            size == "medium" -> listOf(variant(post, "720x720"), variant(post, "360x360"), post.largeUrl, post.downloadUrl)
            else -> listOf(post.largeUrl, post.downloadUrl, post.gridUrl)
        }.filterNotNull().distinct()
        if (urls.isEmpty()) error("No picture address for post ${post.id}")
        var last: Exception? = null
        for (url in urls) {
            val ext = if (video && url == post.downloadUrl) post.downloadExt else extOf(url).ifBlank { post.downloadExt }
            val stage = File(app.cacheDir, "tasker-${post.id}.$ext")
            try {
                val local = if (post.id > 0) Library.local(post.id) else null
                if (local != null && url == post.downloadUrl) {
                    val ins: InputStream? = when (local) {
                        is File -> local.inputStream()
                        is Uri -> app.contentResolver.openInputStream(local)
                        else -> null
                    }
                    if (ins != null) ins.use { i -> stage.outputStream().use { o -> i.copyTo(o) } } else DanbooruApi.download(url, stage)
                } else DanbooruApi.download(url, stage)
                if (stage.length() == 0L) error("empty file")
                val base = rename.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().removeSuffix(".$ext")
                val finalName = when {
                    base.isBlank() -> url.substringBefore('?').substringAfterLast('/').ifBlank { "post-${post.id}.$ext" }
                    total == 1 -> "$base.$ext"
                    else -> "$base($n).$ext"
                }
                // the real size of the file, which depends on the picture size chosen
                val dims = if (video) null else runCatching {
                    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(stage.path, o)
                    o.outWidth to o.outHeight
                }.getOrNull()
                return@withContext store(app, stage, finalName, video, post).also {
                    it.w = dims?.first?.takeIf { v -> v > 0 } ?: post.width
                    it.h = dims?.second?.takeIf { v -> v > 0 } ?: post.height
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            } finally {
                stage.delete()
            }
        }
        throw last ?: IllegalStateException("download failed")
    }

    private fun variant(p: Post, type: String) = p.media?.variants.orEmpty().firstOrNull { it.type == type }?.url

    private fun extOf(url: String) = url.substringBefore('?').substringAfterLast('.', "").lowercase().take(5)

    private fun mime(ext: String) = when (ext.lowercase()) {
        "mp4" -> "video/mp4"; "webm" -> "video/webm"
        "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "avif" -> "image/avif"
        else -> "image/jpeg"
    }

    private fun store(app: Context, file: File, name: String, video: Boolean, post: Post): Made {
        val mime = mime(name.substringAfterLast('.'))
        if (Build.VERSION.SDK_INT < 29) {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES),
                "DanbooruTasker",
            ).apply { mkdirs() }
            val target = File(dir, name)
            file.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(app, arrayOf(target.path), arrayOf(mime), null)
            return Made(post, target.path, Uri.fromFile(target).toString())
        }
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val folder = if (video) "Movies/DanbooruTasker" else "Pictures/DanbooruTasker"
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        }
        val uri = app.contentResolver.insert(base, v) ?: error("Could not create the file")
        try {
            app.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (e: Exception) {
            app.contentResolver.delete(uri, null, null)
            throw e
        }
        var shownName = name
        app.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) shownName = c.getString(0) ?: name
        }
        val root = Environment.getExternalStorageDirectory().path
        return Made(post, "$root/$folder/$shownName", uri.toString())
    }

    private const val MADE_KEY = "tasker_made"

    private fun prefs(app: Context) = app.getSharedPreferences("danbooru", Context.MODE_PRIVATE)

    private fun remember(app: Context, list: List<Made>) {
        val p = prefs(app)
        p.edit().putStringSet(MADE_KEY, (p.getStringSet(MADE_KEY, null).orEmpty() + list.map { it.uri }).toSet()).apply()
    }

    /** Deletes what earlier runs made (only those; never other files in the folder). */
    private fun cleanOld(app: Context) {
        val p = prefs(app)
        p.getStringSet(MADE_KEY, null).orEmpty().forEach { ref ->
            runCatching {
                val u = Uri.parse(ref)
                if (u.scheme == "file") File(u.path.orEmpty()).delete() else app.contentResolver.delete(u, null, null)
            }
        }
        p.edit().remove(MADE_KEY).apply()
    }

    // ---- answer ----------------------------------------------------------

    private fun fail(msg: String) = Result(false, mapOf("%dan_error" to msg, "%errmsg" to msg, "%dan_count" to "0"))

    private fun success(list: List<Made>): Result {
        val f = list.first().post
        val m = LinkedHashMap<String, String>()
        m["%dan_error"] = ""
        m["%dan_count"] = list.size.toString()
        m["%dan_file"] = list.first().path
        m["%dan_files"] = list.joinToString(",") { it.path }
        list.forEachIndexed { i, x -> m["%dan_file${i + 1}"] = x.path }
        m["%dan_uri"] = list.first().uri
        m["%dan_id"] = f.id.toString()
        m["%dan_ids"] = list.joinToString(",") { it.post.id.toString() }
        m["%dan_tags"] = (f.general).trim()
        m["%dan_artist"] = f.artist.trim()
        m["%dan_character"] = f.character.trim()
        m["%dan_rating"] = f.rating
        m["%dan_url"] = "https://danbooru.donmai.us/posts/${f.id}"
        val first = list.first()
        m["%dan_width"] = first.w.toString()
        m["%dan_height"] = first.h.toString()
        m["%dan_size"] = "${first.w}x${first.h}"
        m["%dan_widths"] = list.joinToString(",") { it.w.toString() }
        m["%dan_heights"] = list.joinToString(",") { it.h.toString() }
        m["%dan_sizes"] = list.joinToString(",") { "${it.w}x${it.h}" }
        return Result(true, m)
    }
}
