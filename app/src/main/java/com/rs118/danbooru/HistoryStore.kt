package com.rs118.danbooru

import android.content.Context
import androidx.compose.runtime.mutableStateListOf

/** Saved searches (newest first), kept in SharedPreferences. Each entry is a tag query like "blue_hair 1girl". */
class HistoryStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("danbooru", Context.MODE_PRIVATE)

    val items = mutableStateListOf<String>().also { list ->
        list.addAll(prefs.getString(KEY, "").orEmpty().split('\n').filter { it.isNotBlank() })
    }

    /** Searches kept at the top until unpinned; not part of the recent list and not removed by "Clear all". */
    val pinned = mutableStateListOf<String>().also { list ->
        list.addAll(prefs.getString(PINNED, "").orEmpty().split('\n').filter { it.isNotBlank() })
    }

    fun add(query: String) {
        val q = query.trim()
        if (q.isEmpty() || q in pinned) return
        items.remove(q)
        items.add(0, q)
        while (items.size > MAX) items.removeAt(items.lastIndex)
        save()
    }

    fun remove(query: String) { items.remove(query); pinned.remove(query); save() }

    /** Clears the recent searches (pinned ones stay). */
    fun clear() { items.clear(); save() }

    fun togglePin(query: String) {
        if (pinned.remove(query)) items.add(0, query)
        else { items.remove(query); pinned.add(0, query) }
        save()
    }

    private fun save() {
        prefs.edit().putString(KEY, items.joinToString("\n")).putString(PINNED, pinned.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY = "history"
        const val PINNED = "history_pinned"
        const val MAX = 30
    }
}
