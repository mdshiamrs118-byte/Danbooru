package com.example.danbooru

import android.content.Context
import androidx.compose.runtime.mutableStateListOf

/** Saved searches (newest first), kept in SharedPreferences. Each entry is a tag query like "blue_hair 1girl". */
class HistoryStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("danbooru", Context.MODE_PRIVATE)

    val items = mutableStateListOf<String>().also { list ->
        list.addAll(prefs.getString(KEY, "").orEmpty().split('\n').filter { it.isNotBlank() })
    }

    fun add(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        items.remove(q)
        items.add(0, q)
        while (items.size > MAX) items.removeAt(items.lastIndex)
        save()
    }

    fun remove(query: String) { items.remove(query); save() }

    fun clear() { items.clear(); save() }

    private fun save() { prefs.edit().putString(KEY, items.joinToString("\n")).apply() }

    private companion object {
        const val KEY = "history"
        const val MAX = 30
    }
}
