package com.rs118.danbooru

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** All app settings, saved on the phone. */
object AppSettings {
    private lateinit var prefs: SharedPreferences

    var columns by mutableIntStateOf(2)          // grid columns (1-4)
        private set
    /** Icons of the hold menu on an image, in order (keys of [com.rs118.danbooru.ui.RadialAction]). */
    var radialActions by mutableStateOf("slideshow,favorite,seemore,share,download,copylink,browser")
        private set
    var tasker by mutableStateOf(false)          // lets Tasker pull pictures through the plug-in
        private set
    var previewQuality by mutableIntStateOf(2)   // grid picture size: 0 low, 1 medium, 2 high, 3 highest
        private set
    var endless by mutableStateOf(true)          // endless scrolling on the home feed
        private set
    var ratings by mutableStateOf("gsqe")        // ratings to show: g s q e
        private set
    var slideSeconds by mutableIntStateOf(5)     // seconds per slideshow image
        private set
    var slideLoop by mutableStateOf(true)        // restart the slideshow at the end
        private set
    var colorBackdrop by mutableStateOf(true)    // detail page background takes the picture's colour
        private set
    var dailyPost by mutableStateOf(false)       // a notification every day with the best post
        private set
    var dailyMinutes by mutableIntStateOf(9 * 60)  // time of day for it, in minutes after midnight
        private set
    var dailyMode by mutableIntStateOf(0)        // 0 = top of Danbooru, 1 = from your interests
        private set
    /** Where downloads go on the phone (gallery copy), set apart for pictures and videos. */
    var pictureFolder by mutableStateOf("Pictures/Danbooru")
    var videoFolder by mutableStateOf("Movies/Danbooru")
    var galleryCopy by mutableStateOf(true)      // also copy downloads to the phone gallery
        private set
    var learn by mutableStateOf(true)            // learn recommendation tags from favorites, downloads, searches
        private set
    var useSaved by mutableStateOf(true)         // saved images shape For You
        private set
    var useFavorites by mutableStateOf(true)     // favorites shape For You
        private set
    var useSearch by mutableStateOf(true)        // searches shape For You (at least one of the three stays on)
        private set
    var exploreChips by mutableStateOf(true)     // show a few random "explore" tags in the top bar
        private set

    var maxDownloads by mutableIntStateOf(3)     // images downloading at the same time (1-6)
        private set
    var tagColumns by mutableIntStateOf(1)       // Tags page columns (1-4)
        private set
    var tagEndless by mutableStateOf(true)       // endless scrolling on the Tags page
        private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        columns = prefs.getInt("columns", 2).coerceIn(1, 4)
        tasker = prefs.getBoolean("tasker", false)
        radialActions = prefs.getString("radial_actions", null)?.takeIf { it.isNotBlank() } ?: radialActions
        previewQuality = prefs.getInt("preview_quality", 2).coerceIn(0, 3)
        endless = prefs.getBoolean("endless", true)
        ratings = prefs.getString("ratings", "gsqe").orEmpty().ifEmpty { "gsqe" }
        slideSeconds = prefs.getInt("slide_seconds", 5)
        slideLoop = prefs.getBoolean("slide_loop", true)
        galleryCopy = prefs.getBoolean("gallery_copy", true)
        pictureFolder = prefs.getString("folder_pictures", null)?.takeIf { it.isNotBlank() } ?: pictureFolder
        videoFolder = prefs.getString("folder_videos", null)?.takeIf { it.isNotBlank() } ?: videoFolder
        colorBackdrop = prefs.getBoolean("color_backdrop", true)
        dailyPost = prefs.getBoolean("daily_post", false)
        dailyMinutes = prefs.getInt("daily_minutes", 9 * 60).coerceIn(0, 24 * 60 - 1)
        dailyMode = prefs.getInt("daily_mode", 0)
        learn = prefs.getBoolean("learn", true)
        exploreChips = prefs.getBoolean("explore_chips", true)
        useSaved = prefs.getBoolean("use_saved", true)
        useFavorites = prefs.getBoolean("use_favorites", true)
        useSearch = prefs.getBoolean("use_search", true)
        if (!useSaved && !useFavorites && !useSearch) useSaved = true
        maxDownloads = prefs.getInt("max_downloads", 3).coerceIn(1, 6)
        tagColumns = prefs.getInt("tag_columns", 1).coerceIn(1, 4)
        tagEndless = prefs.getBoolean("tag_endless", true)
    }

    fun allows(rating: String) = rating in ratings

    fun changeRadialActions(keys: List<String>) {
        radialActions = keys.joinToString(",")
        prefs.edit().putString("radial_actions", radialActions).apply()
    }
    fun changeTasker(v: Boolean) { tasker = v; prefs.edit().putBoolean("tasker", v).apply() }
    fun changePreviewQuality(v: Int) { previewQuality = v; prefs.edit().putInt("preview_quality", v).apply() }
    fun changeColumns(v: Int) { columns = v; prefs.edit().putInt("columns", v).apply() }
    fun changeMaxDownloads(v: Int) { maxDownloads = v.coerceIn(1, 6); prefs.edit().putInt("max_downloads", maxDownloads).apply() }
    fun changeTagColumns(v: Int) { tagColumns = v; prefs.edit().putInt("tag_columns", v).apply() }
    fun changeTagEndless(v: Boolean) { tagEndless = v; prefs.edit().putBoolean("tag_endless", v).apply() }
    fun changeEndless(v: Boolean) { endless = v; prefs.edit().putBoolean("endless", v).apply() }
    fun changeSlideSeconds(v: Int) { slideSeconds = v; prefs.edit().putInt("slide_seconds", v).apply() }
    fun changeSlideLoop(v: Boolean) { slideLoop = v; prefs.edit().putBoolean("slide_loop", v).apply() }
    fun changeLearn(v: Boolean) { learn = v; prefs.edit().putBoolean("learn", v).apply() }
    /** Turning off the only active source switches on the next one: Saved → Favorite → Search → Saved. */
    fun changeUseSaved(v: Boolean) = setSources(v, useFavorites || (!v && !useSearch), useSearch)
    fun changeUseFavorites(v: Boolean) = setSources(useSaved, v, useSearch || (!v && !useSaved))
    fun changeUseSearch(v: Boolean) = setSources(useSaved || (!v && !useFavorites), useFavorites, v)
    private fun setSources(saved: Boolean, favorites: Boolean, search: Boolean) {
        useSaved = saved
        useFavorites = favorites
        useSearch = search
        prefs.edit().putBoolean("use_saved", saved).putBoolean("use_favorites", favorites)
            .putBoolean("use_search", search).apply()
    }
    fun changeExploreChips(v: Boolean) { exploreChips = v; prefs.edit().putBoolean("explore_chips", v).apply() }
    fun changeDailyPost(v: Boolean) { dailyPost = v; prefs.edit().putBoolean("daily_post", v).apply() }
    fun changeDailyMinutes(v: Int) { dailyMinutes = v.coerceIn(0, 24 * 60 - 1); prefs.edit().putInt("daily_minutes", dailyMinutes).apply() }
    fun changeDailyMode(v: Int) { dailyMode = v; prefs.edit().putInt("daily_mode", v).apply() }
    fun changeColorBackdrop(v: Boolean) { colorBackdrop = v; prefs.edit().putBoolean("color_backdrop", v).apply() }
    /** Cleans a folder typed by the user: no slashes at the ends or backslashes. */
    fun cleanFolder(s: String) = s.replace('\\', '/').split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." }.joinToString("/")
    fun changePictureFolder(v: String) { pictureFolder = cleanFolder(v).ifBlank { "Pictures/Danbooru" }; prefs.edit().putString("folder_pictures", pictureFolder).apply() }
    fun changeVideoFolder(v: String) { videoFolder = cleanFolder(v).ifBlank { "Movies/Danbooru" }; prefs.edit().putString("folder_videos", videoFolder).apply() }
    /** Android only allows pictures in DCIM or Pictures, and videos also in Movies. */
    fun folderOk(video: Boolean, f: String): Boolean {
        val top = cleanFolder(f).substringBefore('/')
        return top == "DCIM" || top == "Pictures" || (video && top == "Movies")
    }
    fun changeGalleryCopy(v: Boolean) { galleryCopy = v; prefs.edit().putBoolean("gallery_copy", v).apply() }

    /** Turns one rating on/off. At least one rating always stays on. */
    fun toggleRating(r: String) {
        val n = if (r in ratings) ratings.replace(r, "") else ratings + r
        if (n.isEmpty()) return
        ratings = n
        prefs.edit().putString("ratings", n).apply()
    }
}
