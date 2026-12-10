package com.rs118.danbooru

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf

/** Tags you never want to see: posts that have one are left out of every feed, and the tag is left out of tag lists. */
object Blocklist {
    private lateinit var prefs: SharedPreferences
    /** Shown on the Recommendations page. */
    val tags = mutableStateListOf<String>()
    private val set = HashSet<String>()

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        prefs.getStringSet("reco_blocklist", null).orEmpty().filter { it.isNotBlank() }.sorted().forEach { tags.add(it); set.add(it) }
    }

    fun has(tag: String) = tag in set

    fun add(tag: String) {
        val t = tag.trim()
        if (t.isEmpty() || !set.add(t)) return
        tags.add(t)
        tags.sort()
        save()
        Interests.remove(t)      // a blocked tag is not recommended either
    }

    fun remove(tag: String) {
        if (set.remove(tag)) { tags.remove(tag); save() }
    }

    fun blocks(p: Post): Boolean {
        if (set.isEmpty()) return false
        return listOf(p.general, p.character, p.copyright, p.artist, p.meta).any { s -> s.tagList().any { it in set } }
    }

    private fun save() { prefs.edit().putStringSet("reco_blocklist", set.toSet()).apply() }
}
