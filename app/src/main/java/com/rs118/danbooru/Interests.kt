package com.rs118.danbooru

import kotlinx.coroutines.withContext
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** One recommendation tag. [category]: 0 general, 1 artist, 3 copyright, 4 character, 5 meta. */
@Serializable
data class Interest(
    val tag: String,
    val category: Int = 0,
    val score: Double = 0.0,          // 0..1, strength learned from saved / favorite images
    val intensity: Int = 2,           // 1..5, how much of this tag you get
    val userSet: Boolean = false,     // intensity was set by you, so learning no longer changes it
    val enabled: Boolean = true,
    val manual: Boolean = false,      // added by you
    val searches: Int = 0,            // times you searched it
    val boosts: Int = 0,              // images with "See more like this" on that raise it
)

/** What "See more like this" did to one tag, so it can be undone. */
@Serializable
data class Boost(val tag: String, val wasOff: Boolean = false, val wasRemoved: Boolean = false)

/**
 * What you like. Worked out from your saved images and favorites (see [Recommender]) plus searches,
 * or set by hand. No tag type has priority over another.
 */
object Interests {
    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()

    val items = mutableStateListOf<Interest>()
    /** A few random popular tags for variety (top bar and For You). */
    val explore = mutableStateListOf<String>()

    /** Images with "See more like this" on. */
    private val boosted = mutableStateMapOf<Long, List<Boost>>()
    private val removed = HashSet<String>()        // tags you deleted: learning does not bring them back
    private val ignoredPosts = HashSet<Long>()     // images from before a reset: no longer learned from
    private val siteCounts = HashMap<String, Long>()
    private var lastBuild: List<Long>? = null
    private val searchLog = HashMap<String, Pair<Int, Int>>()   // tag -> category, times searched (survives resets)
    /** True while [relearn] is running. */
    var relearning by mutableStateOf(false)
        private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        prefs.getString("interests", null)?.let { s ->
            runCatching { items.addAll(json.decodeFromString<List<Interest>>(s)) }
        }
        removed.addAll(prefs.getStringSet("reco_removed", null).orEmpty())
        prefs.getStringSet("reco_ignored", null).orEmpty().forEach { v -> v.toLongOrNull()?.let { ignoredPosts.add(it) } }
        prefs.getStringSet("reco_searches", null).orEmpty().forEach { line ->
            val x = line.split(' ')
            if (x.size == 3) searchLog[x[0]] = (x[1].toIntOrNull() ?: 0) to (x[2].toIntOrNull() ?: 1)
        }
        items.filter { it.searches > 0 && it.tag !in searchLog }.forEach { searchLog[it.tag] = it.category to it.searches }
        prefs.getString("reco_boosted", null)?.let { s ->
            runCatching { boosted.putAll(json.decodeFromString<Map<Long, List<Boost>>>(s)) }
        }
        // tags learned by the old scoring are dropped once; your own tags stay
        if (prefs.getInt("reco_version", 1) < 2) {
            items.removeAll { !it.manual && !it.userSet }
            for (i in items.indices) items[i] = items[i].copy(score = 0.0)
            prefs.edit().putInt("reco_version", 2).apply()
            save()
        }
    }

    private fun save() {
        prefs.edit()
            .putString("interests", json.encodeToString(items.toList()))
            .putStringSet("reco_removed", removed.toSet())
            .putStringSet("reco_ignored", ignoredPosts.map { it.toString() }.toSet())
            .putStringSet("reco_searches", searchLog.map { (t, v) -> "$t ${v.first} ${v.second}" }.toSet())
            .putString("reco_boosted", json.encodeToString(boosted.toMap()))
            .apply()
    }

    /** False for a tag that only comes from searches while "Use search images" is off. */
    fun active(i: Interest): Boolean =
        i.manual || i.userSet || i.boosts > 0 || i.score > 0 || i.searches == 0 || AppSettings.useSearch

    /** The tags currently in play, whether switched on or off. */
    fun visible(): List<Interest> = items.filter(::active)

    /** 0..1. Your own setting wins over learning; "See more like this" raises either. */
    fun weight(i: Interest): Double {
        val base = if (i.userSet) (i.intensity / 5.0) * (i.intensity / 5.0)
        else maxOf(i.score, if (AppSettings.useSearch) minOf(0.6, 0.15 * i.searches) else 0.0, 0.04)
        return if (i.boosts > 0) minOf(1.0, maxOf(0.64, base + 0.2 * i.boosts)) else base
    }

    private fun intensityFor(w: Double) = kotlin.math.ceil(w * 5).toInt().coerceIn(1, 5)

    /** The images the profile is built from, newest first, according to the two source toggles. */
    private fun likes(): List<Post> {
        val saved = if (AppSettings.useSaved) Library.posts.toList() else emptyList()
        val favs = if (AppSettings.useFavorites) Favorites.posts.toList() else emptyList()
        // both lists are newest first: take turns so neither source is treated as older
        val mixed = ArrayList<Post>(saved.size + favs.size)
        for (i in 0 until maxOf(saved.size, favs.size)) {
            saved.getOrNull(i)?.let { mixed.add(it) }
            favs.getOrNull(i)?.let { mixed.add(it) }
        }
        return mixed.distinctBy { it.id }.filter { it.id !in ignoredPosts }
    }

    /**
     * Recalculates the learned tags. [force] is for explicit actions (a source toggle, a reset);
     * otherwise nothing changes while "Learn from my activity" is off.
     */
    suspend fun rebuild(force: Boolean = false) {
        // learning from a half-read library would drop tags
        Library.awaitReady()
        if (AppSettings.useFavorites) Favorites.sync()
        lock.withLock {
            if (!AppSettings.learn && !force) return
            val likes = likes()
            val ids = likes.map { it.id }
            if (!force && ids == lastBuild) return

            var complete = true
            val candidates = withContext(Dispatchers.Default) { Recommender.candidateTags(likes) }
            val missing = candidates.filter { it !in siteCounts && ',' !in it }
            for (chunk in missing.chunked(50)) {
                try {
                    siteCounts.putAll(DanbooruApi.tagCounts(chunk))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    complete = false      // use guessed shares now and try again next time
                    break
                }
            }

            // read the likes again: they may have changed while the counts were loading
            val now = likes()
            val counts = HashMap(siteCounts)
            applyLearned(withContext(Dispatchers.Default) { Recommender.profile(now, counts) })
            lastBuild = if (complete) now.map { it.id } else null
        }
    }

    private fun applyLearned(learned: List<Learned>) {
        val byTag = learned.filter { it.tag !in removed }.associateBy { it.tag }
        val next = ArrayList<Interest>()
        for (old in items) {
            val l = byTag[old.tag]
            val s = l?.strength ?: 0.0
            val keep = l != null || old.manual || old.userSet || !old.enabled || old.searches > 0 || old.boosts > 0
            if (!keep) continue
            val n = old.copy(score = s, category = l?.category ?: old.category)
            next.add(if (n.userSet) n else n.copy(intensity = intensityFor(weight(n))))
        }
        val have = next.map { it.tag }.toSet()
        byTag.values.filter { it.tag !in have }.forEach {
            next.add(Interest(it.tag, it.category, it.strength, intensityFor(it.strength)))
        }
        if (next != items.toList()) {
            items.clear()
            items.addAll(next)
            save()
        }
    }

    /** Call after saving, deleting, favoriting or unfavoriting. */
    fun likesChanged() { scope.launch { rebuild() } }

    /**
     * Learns again from the sources that are on (images and past searches), including what an earlier reset
     * set aside and tags you deleted. Your own tags, intensities and switched-off tags stay.
     * [done] gets a message to show.
     */
    fun relearn(done: (String) -> Unit) {
        if (relearning) return
        relearning = true
        scope.launch {
            try {
                val synced = !AppSettings.useFavorites || Favorites.sync(force = true)
                ignoredPosts.clear()
                removed.clear()
                lastBuild = null
                save()
                if (AppSettings.useSearch) restoreSearches()
                rebuild(force = true)
                val n = likes().size
                val s = if (AppSettings.useSearch) searchLog.size else 0
                val searched = if (s > 0) " and $s searched tags" else ""
                done(
                    when {
                        !synced -> "Couldn't refresh favorites. Learned from $n posts$searched"
                        n == 0 && s == 0 -> "Nothing to learn from"
                        else -> "Relearned from $n posts$searched"
                    }
                )
            } finally {
                relearning = false
            }
        }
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
                if (cat == null) return@launch
                removed.remove(t)
                searchLog[t] = cat to ((searchLog[t]?.second ?: 0) + 1)
                while (searchLog.size > 100) searchLog.remove(searchLog.entries.minBy { it.value.second }.key)
                val i = items.indexOfFirst { it.tag == t }
                val n = if (i >= 0) items[i].copy(searches = items[i].searches + 1) else Interest(t, cat, searches = 1)
                val done = if (n.userSet) n else n.copy(intensity = intensityFor(weight(n)))
                if (i >= 0) items[i] = done else items.add(done)
                trimSearches()
                save()
            }
        }
    }

    private fun restoreSearches() {
        for ((tag, v) in searchLog) {
            val (cat, times) = v
            val i = items.indexOfFirst { it.tag == tag }
            val n = if (i >= 0) items[i].copy(searches = times) else Interest(tag, cat, searches = times)
            val done = if (n.userSet) n else n.copy(intensity = intensityFor(weight(n)))
            if (i >= 0) items[i] = done else items.add(done)
        }
        trimSearches()
        save()
    }

    /** Forgets everything learned from searches (used when the search history is cleared). */
    fun forgetSearches() {
        searchLog.clear()
        // tags that were only there because you searched them go; the rest lose the search part
        items.removeAll {
            it.searches > 0 && !it.manual && !it.userSet && it.enabled && it.score == 0.0 && it.boosts == 0
        }
        for (i in items.indices) if (items[i].searches > 0) items[i] = refreshed(items[i].copy(searches = 0))
        save()
    }

    private fun trimSearches() {
        fun searchOnly(i: Interest) = !i.manual && !i.userSet && i.enabled && i.score == 0.0 && i.boosts == 0
        while (items.count(::searchOnly) > 20) items.remove(items.filter(::searchOnly).minBy { it.searches })
    }

    /** The tags "See more like this" raised for this image, or null when it is off. */
    fun boostedTags(postId: Long): List<String>? = boosted[postId]?.map { it.tag }

    private fun refreshed(i: Interest) = if (i.userSet) i else i.copy(intensity = intensityFor(weight(i)))

    /**
     * "See more like this": raises one character, artist, series and general tag of the post.
     * The general tag is the one you already like most. Returns those tags.
     */
    fun seeMore(post: Post): List<String> {
        boostedTags(post.id)?.let { return it }
        val known = items.associate { it.tag to weight(it) }
        fun pick(tags: String) = tags.tagList().maxByOrNull { known[it] ?: 0.0 }
        val picks = listOfNotNull(
            pick(post.character)?.let { it to 4 },
            pick(post.artist)?.let { it to 1 },
            pick(post.copyright)?.let { it to 3 },
            pick(post.general)?.takeIf { it in known }?.let { it to 0 },
        )
        if (picks.isEmpty()) return emptyList()
        val done = picks.map { (tag, cat) ->
            val wasRemoved = removed.remove(tag)
            val i = items.indexOfFirst { it.tag == tag }
            val old = if (i >= 0) items[i] else Interest(tag, cat)
            val new = refreshed(old.copy(boosts = old.boosts + 1, enabled = true))
            if (i >= 0) items[i] = new else items.add(new)
            Boost(tag, wasOff = !old.enabled, wasRemoved = wasRemoved)
        }
        boosted[post.id] = done
        save()
        return done.map { it.tag }
    }

    /** Takes back "See more like this" for this image. */
    fun undoSeeMore(postId: Long) {
        val done = boosted.remove(postId) ?: return
        for (b in done) {
            if (b.wasRemoved) removed.add(b.tag)
            val i = items.indexOfFirst { it.tag == b.tag }
            if (i < 0) continue
            val n = items[i].copy(boosts = (items[i].boosts - 1).coerceAtLeast(0))
            val off = if (b.wasOff && n.boosts == 0) n.copy(enabled = false) else n
            val noReason = !off.manual && !off.userSet && off.enabled && off.boosts == 0 && off.score == 0.0 && off.searches == 0
            if (noReason) items.removeAt(i) else items[i] = refreshed(off)
        }
        save()
    }

    fun add(tag: String, category: Int) {
        val t = tag.trim()
        if (t.isEmpty()) return
        removed.remove(t)
        val i = items.indexOfFirst { it.tag == t }
        if (i >= 0) items[i] = items[i].copy(enabled = true, manual = true, userSet = true)
        else items.add(Interest(t, category, intensity = 3, userSet = true, manual = true))
        save()
    }

    fun setIntensity(tag: String, n: Int) {
        val i = items.indexOfFirst { it.tag == tag }
        if (i >= 0) { items[i] = items[i].copy(intensity = n.coerceIn(1, 5), userSet = true, boosts = 0); save() }
    }

    fun toggle(tag: String) {
        val i = items.indexOfFirst { it.tag == tag }
        if (i >= 0) { items[i] = items[i].copy(enabled = !items[i].enabled); save() }
    }

    fun remove(tag: String) {
        items.removeAll { it.tag == tag }
        removed.add(tag)
        // an image whose boosted tags are all gone is no longer highlighted
        for ((id, list) in boosted.toMap()) {
            val left = list.filter { it.tag != tag }
            if (left.isEmpty()) boosted.remove(id) else boosted[id] = left
        }
        save()
    }

    private fun forgetLikes() {
        Library.posts.forEach { ignoredPosts.add(it.id) }
        Favorites.posts.forEach { ignoredPosts.add(it.id) }
        lastBuild = null
    }

    /** Starts learning afresh: current images and searches stop counting. */
    fun removeLearned() {
        forgetLikes()
        items.removeAll { !it.manual && !it.userSet && it.boosts == 0 }
        for (i in items.indices) items[i] = items[i].copy(score = 0.0, searches = 0)
        save()
    }

    fun clearAll() { forgetLikes(); items.clear(); removed.clear(); boosted.clear(); save() }

    /** Changes with [shuffleChips]; the top-bar tags are drawn from it, so they stay put between recompositions. */
    private var chipSeed by mutableIntStateOf(Random.nextInt())

    /** Draws a new set of top-bar tags (and new explore tags). */
    fun shuffleChips() {
        chipSeed = Random.nextInt()
        rerollExplore()
    }

    /**
     * Top-bar tags: your three strongest interests always, then a few more drawn at random
     * (stronger ones more often), so the bar is not the same every time.
     */
    fun chipTags(): List<String> {
        val ranked = items.filter { it.enabled && active(it) }.map { it to weight(it) }.sortedByDescending { it.second }
        val out = ranked.take(3).mapTo(ArrayList()) { it.first.tag }
        val rest = ranked.drop(3).toMutableList()
        val rnd = Random(chipSeed)
        repeat(minOf(5, rest.size)) {
            var r = rnd.nextDouble() * rest.sumOf { it.second }
            val idx = rest.indexOfFirst { r -= it.second; r <= 0 }.coerceAtLeast(0)
            out.add(rest.removeAt(idx).first.tag)
        }
        return out
    }

    /** Tags the For You feed draws from. With nothing learned yet it falls back to popular posts. */
    fun pool(): List<Interest> =
        items.filter { it.enabled && active(it) }.ifEmpty { listOf(Interest("order:rank", intensity = 3)) }

    /** Picks up to [k] interests at random, stronger ones more often. */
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

    private var popular: List<String> = emptyList()

    /** Loads the popular tags once and picks the first few explore tags. */
    suspend fun loadExplore() {
        if (popular.isNotEmpty()) return
        popular = try {
            DanbooruApi.popularTags(3) + DanbooruApi.popularTags(4)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }.ifEmpty { listOf("scenery", "original", "landscape", "cat", "touhou", "genshin_impact") }
        rerollExplore()
    }

    /** Picks a few random popular tags you have not got yet, for variety. */
    private fun rerollExplore() {
        if (popular.isEmpty()) return
        val have = items.map { it.tag }.toSet()
        val next = popular.filter { it !in have && !Blocklist.has(it) }.distinct().shuffled().take(3)
        explore.clear()
        explore.addAll(next)
    }
}
