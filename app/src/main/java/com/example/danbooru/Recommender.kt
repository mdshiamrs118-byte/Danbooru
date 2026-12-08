package com.example.danbooru

import kotlin.math.ln
import kotlin.math.min

/** A tag found in the images you liked. [strength] is 0..1, where 1 is your strongest tag. */
data class Learned(val tag: String, val category: Int, val strength: Double)

/**
 * The For You maths. No Android code in here.
 *
 * No tag type is ranked above another. A tag counts when it shows up in your liked images
 * much more often than it does on Danbooru as a whole.
 */
object Recommender {
    /** Roughly how many posts Danbooru has. Only used to turn a tag's post count into a share. */
    private const val SITE_POSTS = 9_000_000.0
    private const val MAX_LEARNED = 50
    private const val MAX_GENERAL = 20

    private fun tagsOf(p: Post): List<Pair<String, Int>> =
        p.character.tagList().map { it to 4 } + p.artist.tagList().map { it to 1 } +
            p.copyright.tagList().map { it to 3 } + p.general.tagList().map { it to 0 }

    /** Tags on a large part of all posts; only needed when real counts are missing. */
    private val veryCommon = setOf(
        "1girl", "1boy", "solo", "looking_at_viewer", "long_hair", "short_hair", "breasts",
        "smile", "blush", "open_mouth", "simple_background", "white_background",
    )

    /** Share assumed when a tag's real post count could not be loaded. */
    private fun guessShare(category: Int) = when (category) { 4 -> 0.003; 1 -> 0.0005; 3 -> 0.03; else -> 0.08 }

    /** Tags worth looking up the site-wide post count for. */
    fun candidateTags(likes: List<Post>, limit: Int = 300): List<String> {
        val n = HashMap<String, Int>()
        likes.forEach { p -> tagsOf(p).forEach { (t, _) -> n[t] = (n[t] ?: 0) + 1 } }
        val minCount = if (likes.size < 5) 1 else 2
        return n.entries.filter { it.value >= minCount }.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    /** [likes] newest first. [siteCounts] maps a tag to its number of posts on Danbooru. */
    fun profile(likes: List<Post>, siteCounts: Map<String, Long>): List<Learned> {
        if (likes.isEmpty()) return emptyList()
        val count = HashMap<String, Int>()
        val mass = HashMap<String, Double>()
        val category = HashMap<String, Int>()
        var total = 0.0
        likes.forEachIndexed { i, p ->
            // newer likes count more: half as much every 100 images
            val w = Math.pow(0.5, i / 100.0)
            total += w
            tagsOf(p).forEach { (t, c) ->
                count[t] = (count[t] ?: 0) + 1
                mass[t] = (mass[t] ?: 0.0) + w
                category[t] = c
            }
        }
        val minCount = if (likes.size < 5) 1 else 2
        val raw = HashMap<String, Double>()
        for ((t, n) in count) {
            if (n < minCount) continue
            val mine = mass.getValue(t) / total
            val site = siteCounts[t]?.takeIf { it > 0 }?.let { it / SITE_POSTS } ?: if (t in veryCommon) 0.5 else guessShare(category.getValue(t))
            val s = mine * ln(mine / site) * (n / (n + 2.0))
            if (s > 0) raw[t] = s
        }

        // A series liked mostly through one character is really a liking for that character.
        val series = raw.keys.filter { category[it] == 3 }
        for (c in series) {
            val inSeries = likes.filter { c in it.copyright.tagList() }
            if (inSeries.isEmpty()) continue
            val top = inSeries.flatMap { it.character.tagList() }.groupingBy { it }.eachCount()
                .filterKeys { it in raw }.values.maxOrNull() ?: continue
            val dominance = top.toDouble() / inSeries.size
            if (dominance > 0.5) raw[c] = raw.getValue(c) * (1.0 - 1.2 * (dominance - 0.5))
        }

        val sorted = raw.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
        var general = 0
        val kept = sorted.filter { category[it.key] != 0 || ++general <= MAX_GENERAL }.take(MAX_LEARNED)
        val best = kept.firstOrNull()?.value ?: return emptyList()
        return kept.map { Learned(it.key, category.getValue(it.key), it.value / best) }
    }

    /**
     * How well [p] matches the tag [weights]. Only the best few tags of each type count,
     * so a post does not win just by having a very long tag list.
     */
    fun match(p: Post, weights: Map<String, Double>): Double {
        fun best(tags: String, k: Int) = tags.tagList().mapNotNull { weights[it] }.sortedDescending().take(k)
            .foldIndexed(0.0) { i, sum, w -> sum + w / (i + 1) }
        return best(p.character, 2) + best(p.artist, 2) + best(p.copyright, 2) + best(p.general, 4)
    }

    /** Match plus a small bonus for how many people favorited the post. */
    fun score(p: Post, weights: Map<String, Double>): Double =
        match(p, weights) + 0.25 * min(1.0, ln(1.0 + p.favCount.coerceAtLeast(0)) / ln(1000.0))

    /**
     * Takes up to [size] posts from [ranked] (best first), allowing at most [cap] per artist and per character.
     * A narrow taste would leave the page nearly empty, so it is topped up to half size in rank order.
     */
    fun diversify(ranked: List<Post>, size: Int, cap: Int = 4): List<Post> {
        val used = HashMap<String, Int>()
        val out = ArrayList<Post>()
        val held = ArrayList<Post>()
        for (p in ranked) {
            if (out.size >= size) break
            val keys = listOfNotNull(
                p.artist.tagList().firstOrNull()?.let { "a:$it" },
                p.character.tagList().firstOrNull()?.let { "c:$it" },
            )
            if (keys.any { (used[it] ?: 0) >= cap }) { held.add(p); continue }
            keys.forEach { used[it] = (used[it] ?: 0) + 1 }
            out.add(p)
        }
        if (out.size < size / 2) out.addAll(held.take(size / 2 - out.size))
        return out
    }
}
