package com.example.danbooru

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

object DanbooruApi {
    const val BASE = "https://danbooru.donmai.us"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "Danbooru/0.1 (Android)")
                    .build()
            )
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
                if (!r.isSuccessful) error("HTTP ${r.code}")
                json.decodeFromString<List<Post>>(r.body!!.string())
            }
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
                json.decodeFromString<List<TagSuggestion>>(r.body!!.string()).filter { it.value.isNotBlank() }
            }
        } catch (e: java.io.IOException) {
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
            }
        }
    }
}
