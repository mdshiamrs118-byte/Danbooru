package com.example.danbooru

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow
import kotlin.random.Random

/** One recommendation tag. [category]: 0 general, 1 artist, 3 copyright, 4 character, 5 meta. */
@Serializable
data class Interest(
    val tag: String,
    val category: Int = 0,
    val score: Double = 0.0,          // learned from activity
    val intensity: Int = 2,           // 1..5, how much of this tag you get
    val userSet: Boolean = false,     // intensity was set by you, so learning no longer changes it
    val enabled: Boolean = true,
    val manual: Boolean = false,      // added by you
)

/**
 * What you like. Grows from favorites, downloads and searches, or by hand.
 * Priority is character > artist > copyright; general tags count much less.
 */
object Interests {
    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val items = mutableStateListOf<Interest>()
    /** A few random popular tags for variety (top bar and For You). */
    val explore = mutableStateListOf<String>()

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        prefs.getString("interests", null)?.let { s ->
            runCatching { items.addAll(json.decodeFromString<List<Interest>>(s)) }
        }
    }

    private fun save() { prefs.edit().putString("interests", json.encodeToString(items.toList())).apply() }

    fun catMult(c: Int): Double = when (c) { 4 -> 3.0; 1 -> 2.0; 3 -> 1.5; 5 -> 0.1; else -> 0.4 }
    fun catName(c: Int): String = when (c) { 4 -> "Character"; 1 -> "Artist"; 3 -> "Copyright"; 5 -> "Meta"; else -> "General" }
    fun weight(i: Interest): Double = i.intensity.toDouble().pow(2) * catMult(i.category)
    private fun scoreToIntensity(s: Double) = when { s < 3 -> 1; s < 8 -> 2; s < 16 -> 3; s < 30 -> 4; else -> 5 }

    private fun bump(tag: String, cat: Int, delta: Double) {
        val t = tag.trim()
        if (t.isEmpty()) return
        val i = items.indexOfFirst { it.tag == t }
        if (i >= 0) {
            val c = items[i]
            val s = c.score + delta
            items[i] = c.copy(score = s, intensity = if (c.userSet) c.intensity else scoreToIntensity(s))
        } else {
            items.add(Interest(t, cat, delta, scoreToIntensity(delta)))
        }
    }

    private fun trim() {
        while (items.size > 80) {
            val victim = items.filter { !it.manual && !it.userSet }.minByOrNull { it.score } ?: break
            items.remove(victim)
        }
    }

    /** A favorite (base 5) or download (base 4) of [post] teaches the app its tags. */
    fun learn(post: Post, base: Double) {
        if (!AppSettings.learn) return
        post.character.tagList().take(3).forEach { bump(it, 4, base * 3.0) }
        post.artist.tagList().take(2).forEach { bump(it, 1, base * 2.0) }
        post.copyright.tagList().take(2).forEach { bump(it, 3, base * 1.5) }
        post.general.tagList().take(3).forEach { bump(it, 0, base * 0.3) }
        trim(); save()
    }

    /** Searching a tag teaches the app too. The tag's category is looked up first. */
    fun noteSearch(query: String) {
        if (!AppSettings.learn) return
        query.split(' ').filter { it.isNotBlank() && !it.startsWith("-") && ':' !in it }.take(3).forEach { t ->
            scope.launch {
                val cat = try {
                    DanbooruApi.tagCategory(t)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (cat != null) { bump(t, cat, 3.0 * catMult(cat)); trim(); save() }
            }
        }
    }

    /** "See more like this": the post's highest-priority tags go to the highest intensity. Returns those tags. */
    fun seeMore(post: Post): List<String> {
        val picks: List<Pair<String, Int>> = listOf(
            post.character.tagList().take(3).map { it to 4 },
            post.artist.tagList().take(2).map { it to 1 },
            post.copyright.tagList().take(2).map { it to 3 },
            post.general.tagList().take(3).map { it to 0 },
        ).firstOrNull { it.isNotEmpty() } ?: return emptyList()
        for ((tag, cat) in picks) {
            val i = items.indexOfFirst { it.tag == tag }
            if (i >= 0) items[i] = items[i].copy(intensity = 5, userSet = true, enabled = true)
            else items.add(Interest(tag, cat, 0.0, 5, userSet = true))
        }
        trim(); save()
        return picks.map { it.first }
    }

    fun add(tag: String, category: Int) {
        val t = tag.trim()
        if (t.isEmpty()) return
        val i = items.indexOfFirst { it.tag == t }
        if (i >= 0) items[i] = items[i].copy(enabled = true, manual = true, userSet = true)
        else items.add(Interest(t, category, 0.0, 3, userSet = true, manual = true))
        save()
    }

    fun setIntensity(tag: String, n: Int) {
        val i = items.indexOfFirst { it.tag == tag }
        if (i >= 0) { items[i] = items[i].copy(intensity = n.coerceIn(1, 5), userSet = true); save() }
    }

    fun toggle(tag: String) {
        val i = items.indexOfFirst { it.tag == tag }
        if (i >= 0) { items[i] = items[i].copy(enabled = !items[i].enabled); save() }
    }

    fun remove(tag: String) { items.removeAll { it.tag == tag }; save() }
    fun removeLearned() { items.removeAll { !it.manual && !it.userSet }; save() }
    fun clearAll() { items.clear(); save() }

    /** Top-bar tags: your strongest interests first. */
    fun chipTags(): List<String> =
        items.filter { it.enabled }.sortedWith(compareByDescending<Interest> { weight(it) }.thenByDescending { it.score })
            .take(8).map { it.tag }

    /** Tags the For You feed draws from. With nothing learned yet it falls back to popular posts. */
    fun pool(): List<Interest> =
        items.filter { it.enabled }.ifEmpty { listOf(Interest("order:rank", 0, 0.0, 3)) }

    /** Picks up to [k] interests at random, more intense and higher priority ones more often. */
    fun pick(pool: List<Interest>, k: Int): List<Interest> {
        val rest = pool.toMutableList()
        val out = mutableListOf<Interest>()
        repeat(minOf(k, rest.size)) {
            var r = Random.nextDouble() * rest.sumOf { weight(it) }
            val idx = rest.indexOfFirst { r -= weight(it); r <= 0 }.coerceAtLeast(0)
            out.add(rest.removeAt(idx))
        }
        return out
    }

    /** Picks a few random popular tags you have not got yet, for variety. */
    suspend fun loadExplore() {
        if (explore.isNotEmpty()) return
        val popular = try {
            DanbooruApi.popularTags(3) + DanbooruApi.popularTags(4)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }.ifEmpty { listOf("scenery", "original", "landscape", "cat", "touhou", "genshin_impact") }
        val have = items.map { it.tag }.toSet()
        explore.addAll(popular.filter { it !in have }.distinct().shuffled().take(3))
    }
}
