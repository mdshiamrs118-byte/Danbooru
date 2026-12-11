package com.rs118.danbooru.tasker

import android.os.Bundle

/** What one Tasker action asks for. Kept as plain strings so Tasker can fill any field with %variables. */
data class TaskerParams(
    val source: String = "tags",      // tags | home | foryou | saved | favorites
    val tags: String = "",
    val pick: String = "random",      // random | first | last | range
    val from: String = "1",
    val to: String = "1",
    val count: String = "1",
    val size: String = "large",       // original | large | preview
    val videos: Boolean = false,
    val clean: Boolean = true,        // delete the pictures an earlier run made
    val name: String = "",            // new file name; blank keeps the original name
) {
    fun toBundle() = Bundle().apply {
        putInt(V, 1)
        putString("source", source); putString("tags", tags); putString("pick", pick)
        putString("from", from); putString("to", to); putString("count", count); putString("size", size)
        putString("videos", videos.toString()); putString("clean", clean.toString()); putString("name", name)
        // Tasker replaces %variables inside these fields before it fires the action
        putString(REPLACE, "tags from to count name")
    }

    val countN get() = (count.trim().toIntOrNull() ?: 1).coerceIn(1, 20)
    val fromN get() = (from.trim().toIntOrNull() ?: 1).coerceAtLeast(1)
    val toN get() = (to.trim().toIntOrNull() ?: fromN).coerceAtLeast(fromN)

    fun blurb(): String {
        val what = when (source) {
            "tags" -> tags.ifBlank { "all posts" }
            "home" -> "all posts"
            "foryou" -> "For You"
            "saved" -> "saved"
            else -> "favorites"
        }
        val which = when (pick) {
            "first" -> "first $count"
            "last" -> "last $count"
            "range" -> "No. $from-$to"
            else -> "random $count"
        }
        return "$what · $which"
    }

    companion object {
        private const val V = "version"
        const val REPLACE = "net.dinglisch.android.tasker.extras.VARIABLE_REPLACE_KEYS"
        const val RELEVANT = "net.dinglisch.android.tasker.extras.RELEVANT_VARIABLES"
        val VARIABLES = listOf(
            "%dan_file\nFile\nPath of the first picture",
            "%dan_files\nFiles\nAll paths, separated by commas",
            "%dan_file1\nFile 1\nPaths %dan_file1, %dan_file2 ...",
            "%dan_uri\nUri\nContent address of the first picture",
            "%dan_id\nPost ID\nID of the first post",
            "%dan_ids\nPost IDs\nAll IDs, separated by commas",
            "%dan_count\nCount\nHow many pictures were pulled",
            "%dan_tags\nTags\nTags of the first post",
            "%dan_artist\nArtist\nArtist of the first post",
            "%dan_character\nCharacter\nCharacters of the first post",
            "%dan_rating\nRating\ng, s, q or e",
            "%dan_url\nPost link\nDanbooru page of the first post",
            "%dan_width\nWidth\nWidth of the first picture, in pixels",
            "%dan_height\nHeight\nHeight of the first picture, in pixels",
            "%dan_size\nSize\nWidth x height of the first picture, like 850x1200",
            "%dan_widths\nWidths\nWidth of every picture, separated by commas",
            "%dan_heights\nHeights\nHeight of every picture, separated by commas",
            "%dan_sizes\nSizes\nWidth x height of every picture, like 850x1200,900x900",
            "%dan_error\nError\nWhat went wrong, empty when fine",
        )

        fun from(b: Bundle?): TaskerParams {
            if (b == null) return TaskerParams()
            fun s(k: String, d: String) = b.getString(k) ?: d
            return TaskerParams(
                s("source", "tags"), s("tags", ""), s("pick", "random"), s("from", "1"), s("to", "1"),
                s("count", "1"), s("size", "large"), s("videos", "false") == "true", s("clean", "true") == "true", s("name", ""),
            )
        }
    }
}
