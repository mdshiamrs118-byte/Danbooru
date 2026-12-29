package com.rs118.danbooru

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException

object DanbooruApi {
    const val BASE = "https://danbooru.donmai.us"
    private const val HOST = "danbooru.donmai.us"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val mine = req.url.host == HOST
            val b = req.newBuilder().header("User-Agent", "Danbooru/0.1 (Android)")
            // logged-in session cookie goes only to Danbooru itself
            if (mine && req.header("Cookie") == null && Session.cookie.isNotBlank()) {
                b.header("Cookie", Session.cookie)
            }
            val resp = chain.proceed(b.build())
            if (mine) {
                val sc = resp.headers("Set-Cookie")
                if (sc.isNotEmpty()) Session.mergeCookies(sc)
            }
            resp
        }
        .build()

    suspend fun posts(tags: String, page: Int, limit: Int = 30): List<Post> =
        withContext(Dispatchers.IO) {
            val url = BASE.toHttpUrl().newBuilder()
                .addPathSegments("posts.json")
                .addQueryParameter("tags", tags)
                .addQueryParameter("page", page.toString())
                .addQueryParameter("limit", limit.toString())
                .build()
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) {
                    if (r.code == 422 && !Session.loggedIn) error("Too many tags for a guest. Log in (Account tab) to search with more tags.")
                    error("HTTP ${r.code}")
                }
                json.decodeFromString<List<Post>>(r.body!!.string())
            }
        }

    class Comment(val author: String, val body: String, val date: String, val score: Int)
    class Note(val body: String)

    private fun getJson(url: okhttp3.HttpUrl): kotlinx.serialization.json.JsonElement =
        client.newCall(Request.Builder().url(url).header("User-Agent", "Danbooru-app").header("Accept", "application/vnd.github+json").build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            json.parseToJsonElement(r.body!!.string())
        }

    private fun JsonObject.text(k: String): String =
        (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    private fun JsonObject.num(k: String): Long =
        (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L

    /** Comments on a post, oldest first. */
    suspend fun comments(postId: Long): List<Comment> = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("comments.json")
            .addQueryParameter("group_by", "comment")
            .addQueryParameter("search[post_id]", postId.toString())
            .addQueryParameter("limit", "50")
            .build()
        val items = getJson(url).jsonArray.mapNotNull { it as? JsonObject }.filter { it["is_deleted"]?.toString() != "true" }
        val ids = items.map { it.num("creator_id") }.filter { it > 0 }.distinct()
        val names = if (ids.isEmpty()) emptyMap() else runCatching {
            val u = BASE.toHttpUrl().newBuilder()
                .addPathSegments("users.json")
                .addQueryParameter("search[id]", ids.joinToString(","))
                .addQueryParameter("limit", "100")
                .build()
            getJson(u).jsonArray.mapNotNull { it as? JsonObject }.associate { it.num("id") to it.text("name") }
        }.getOrDefault(emptyMap())
        items.map {
            val id = it.num("creator_id")
            Comment(
                author = names[id]?.takeIf { n -> n.isNotBlank() }?.replace('_', ' ') ?: "User #$id",
                body = it.text("body"),
                date = it.text("created_at").take(10),
                score = it.num("score").toInt(),
            )
        }.reversed()
    }

    /** The translation notes drawn on a post. */
    suspend fun notes(postId: Long): List<Note> = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("notes.json")
            .addQueryParameter("search[post_id]", postId.toString())
            .addQueryParameter("limit", "100")
            .build()
        getJson(url).jsonArray.mapNotNull { it as? JsonObject }
            .filter { it["is_active"]?.toString() != "false" }
            .map { Note(it.text("body")) }.filter { it.body.isNotBlank() }
    }

    class Similar(val post: Post, val score: Double?)

    /**
     * Posts that look like [base] (Danbooru's image match). The Boolean is true for a real image match; when that
     * isn't available the answer is posts that share the artist and character tags, and it is false.
     */
    suspend fun similar(base: Post): Pair<List<Similar>, Boolean> = withContext(Dispatchers.IO) {
        val matched = runCatching {
            val url = BASE.toHttpUrl().newBuilder()
                .addPathSegments("iqdb_queries.json")
                .addQueryParameter("search[post_id]", base.id.toString())
                .addQueryParameter("limit", "40")
                .build()
            getJson(url).jsonArray.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val p = o["post"] as? JsonObject ?: return@mapNotNull null
                val post = json.decodeFromJsonElement(Post.serializer(), p)
                Similar(post, (o["score"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull())
            }.filter { it.post.id != base.id }
        }.getOrNull().orEmpty()
        if (matched.isNotEmpty()) return@withContext matched to true
        val tags = (base.artist.tagList().take(1) + base.character.tagList().take(1) + base.copyright.tagList().take(1)).take(2)
        if (tags.isEmpty()) return@withContext emptyList<Similar>() to false
        posts(tags.joinToString(" "), 1, 40).filter { it.id != base.id }.map { Similar(it, null) } to false
    }

    /** Tags that often appear together with [query]; skips meta tags. */
    suspend fun relatedTags(query: String): List<String> = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("related_tag.json")
            .addQueryParameter("query", query)
            .build()
        val root = getJson(url) as? JsonObject ?: return@withContext emptyList()
        val arr = (root["related_tags"] ?: root["tags"]) as? kotlinx.serialization.json.JsonArray ?: return@withContext emptyList()
        arr.mapNotNull { e ->
            when (e) {
                is JsonObject -> {
                    val t = e["tag"] as? JsonObject ?: e
                    if (t.num("category") == 5L) null else t.text("name").ifBlank { null }
                }
                is kotlinx.serialization.json.JsonArray -> (e.firstOrNull() as? kotlinx.serialization.json.JsonPrimitive)?.content
                else -> null
            }
        }
    }

    /** What the wiki and artist pages say about one tag. Every part may be empty. */
    class TagAbout(val wiki: String, val otherNames: List<String>, val group: String, val urls: List<String>)

    suspend fun tagAbout(tag: String, category: Int): TagAbout = withContext(Dispatchers.IO) {
        val names = LinkedHashSet<String>()
        var wiki = ""
        runCatching {
            val u = BASE.toHttpUrl().newBuilder().addPathSegment("wiki_pages").addPathSegment("$tag.json").build()
            val o = getJson(u) as? JsonObject
            if (o != null) {
                wiki = o.text("body")
                (o["other_names"] as? kotlinx.serialization.json.JsonArray)?.forEach {
                    (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { n -> names.add(n) }
                }
            }
        }
        var group = ""
        val urls = ArrayList<String>()
        if (category == 1) {
            runCatching {
                val u = BASE.toHttpUrl().newBuilder().addPathSegments("artists.json")
                    .addQueryParameter("search[name]", tag).addQueryParameter("limit", "1").build()
                val o = (getJson(u) as? kotlinx.serialization.json.JsonArray)?.firstOrNull() as? JsonObject
                if (o != null) {
                    group = o.text("group_name")
                    (o["other_names"] as? kotlinx.serialization.json.JsonArray)?.forEach {
                        (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { n -> names.add(n) }
                    }
                }
            }
            runCatching {
                val u = BASE.toHttpUrl().newBuilder().addPathSegments("artist_urls.json")
                    .addQueryParameter("search[artist][name]", tag).addQueryParameter("limit", "20").build()
                (getJson(u) as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it as? JsonObject }
                    ?.filter { it["is_active"]?.toString() != "false" }
                    ?.forEach { o -> o.text("url").takeIf { it.startsWith("http") }?.let { urls.add(it) } }
            }
        }
        TagAbout(wiki, names.toList(), group, urls.distinct())
    }

    /** Tag suggestions for [query] (underscores, no leading '-'). Falls back to prefix match on /tags.json. */
    suspend fun suggest(query: String): List<TagSuggestion> = withContext(Dispatchers.IO) {
        try {
            val url = BASE.toHttpUrl().newBuilder()
                .addPathSegments("autocomplete.json")
                .addQueryParameter("search[query]", query)
                .addQueryParameter("search[type]", "tag_query")
                .addQueryParameter("version", "1")
                .addQueryParameter("limit", "12")
                .build()
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                json.decodeFromString<List<TagSuggestion>>(r.body!!.string()).filter { it.value.isNotBlank() }.distinctBy { it.value }
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            val url = BASE.toHttpUrl().newBuilder()
                .addPathSegments("tags.json")
                .addQueryParameter("search[name_matches]", "$query*")
                .addQueryParameter("search[order]", "count")
                .addQueryParameter("limit", "12")
                .build()
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                json.decodeFromString<List<TagRow>>(r.body!!.string())
                    .map { TagSuggestion(it.name.replace('_', ' '), it.name, it.category, it.postCount) }
                    .distinctBy { it.value }
            }
        }
    }

    /** The logged-in user's profile, or null when [cookie] is not a valid session. */
    suspend fun profile(cookie: String): JsonObject? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("$BASE/profile.json").header("Cookie", cookie).build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use null
                (json.parseToJsonElement(r.body!!.string()) as? JsonObject)?.takeIf { it["id"] != null }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Downloads [url] into [dest]. [expected] is used when the server does not say how big the file is. */
    suspend fun download(url: String, dest: File, expected: Long = 0, onProgress: (Long, Long) -> Unit = { _, _ -> }) = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            val body = r.body!!
            val total = body.contentLength().takeIf { it > 0 } ?: expected
            val job = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
            body.byteStream().use { input ->
                dest.outputStream().use { out ->
                    copyWithProgress(input, out) { done ->
                        job?.ensureActive()          // a cancelled download stops here instead of finishing the file
                        onProgress(done, total)
                    }
                }
            }
        }
    }

    /** A small text file from any address. */
    suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body!!.string()
        }
    }

    /** The last security token and whose it is. */
    @Volatile private var token: Pair<Long, String>? = null

    private suspend fun csrf(): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url("$BASE/").build()).execute().use { r ->
            val html = r.body!!.string()
            Regex("""name="csrf-token"\s+content="([^"]+)"""").find(html)?.groupValues?.get(1)
                ?: error("No CSRF token")
        }
    }

    suspend fun isFavorite(postId: Long, userId: Long): Boolean = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("favorites.json")
            .addQueryParameter("search[post_id]", postId.toString())
            .addQueryParameter("search[user_id]", userId.toString())
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")     // unknown is not the same as "no"
            json.parseToJsonElement(r.body!!.string()).jsonArray.isNotEmpty()
        }
    }

    suspend fun setFavorite(postId: Long, on: Boolean) = withContext(Dispatchers.IO) {
        val user = Session.userId
        fun send(key: String): Int {
            val b = Request.Builder().header("X-CSRF-Token", key)
            val req = if (on) b.url("$BASE/favorites.json?post_id=$postId").post("".toRequestBody()).build()
            else b.url("$BASE/favorites/$postId.json").delete().build()
            return client.newCall(req).execute().use { it.code }
        }
        suspend fun fresh() = csrf().also { token = user to it }
        val kept = token?.takeIf { it.first == user }?.second
        var code = send(kept ?: fresh())
        // a kept token stops working after logging in again: get a new one and try once more
        if (code !in 200..299 && kept != null) code = send(fresh())
        if (code !in 200..299) error("HTTP $code")
    }

    /** Most used tag names of one category (3 = copyright, 4 = character). */
    suspend fun popularTags(category: Int, limit: Int = 40): List<String> = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("tags.json")
            .addQueryParameter("search[category]", category.toString())
            .addQueryParameter("search[order]", "count")
            .addQueryParameter("limit", limit.toString())
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            json.decodeFromString<List<TagRow>>(r.body!!.string()).map { it.name }.filter { it.isNotBlank() }
        }
    }

    /** One page of the tag list. Null filters are left out (= "any"). [order] is newest | count | name. */
    suspend fun tags(
        name: String, category: Int?, order: String,
        deprecated: Boolean?, hasWiki: Boolean?, hasArtist: Boolean?, hideEmpty: Boolean,
        page: Int, limit: Int = 60,
    ): List<TagRow> = withContext(Dispatchers.IO) {
        val b = BASE.toHttpUrl().newBuilder()
            .addPathSegments("tags.json")
            .addQueryParameter("search[order]", order)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("limit", limit.toString())
        val n = name.trim().lowercase().replace(Regex("\\s+"), "_")
        if (n.isNotEmpty()) b.addQueryParameter("search[name_matches]", if ('*' in n) n else "$n*")
        category?.let { b.addQueryParameter("search[category]", it.toString()) }
        deprecated?.let { b.addQueryParameter("search[is_deprecated]", it.toString()) }
        hasWiki?.let { b.addQueryParameter("search[has_wiki_page]", it.toString()) }
        hasArtist?.let { b.addQueryParameter("search[has_artist]", it.toString()) }
        if (hideEmpty) b.addQueryParameter("search[hide_empty]", "true")
        client.newCall(Request.Builder().url(b.build()).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            json.decodeFromString<List<TagRow>>(r.body!!.string()).filter { it.name.isNotBlank() }
        }
    }

    /** Number of posts of each of [names] (at most a few dozen at a time). */
    suspend fun tagCounts(names: List<String>): Map<String, Long> = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("tags.json")
            .addQueryParameter("search[name_comma]", names.joinToString(","))
            .addQueryParameter("limit", names.size.toString())
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            json.decodeFromString<List<TagRow>>(r.body!!.string()).associate { it.name to it.postCount }
        }
    }

    /** Category of an exact tag name (0 general, 1 artist, 3 copyright, 4 character, 5 meta), or null if unknown. */
    suspend fun tagCategory(name: String): Int? = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("tags.json")
            .addQueryParameter("search[name]", name)
            .addQueryParameter("limit", "1")
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return@use null
            json.decodeFromString<List<TagRow>>(r.body!!.string()).firstOrNull()?.category
        }
    }
}
