package com.rs118.danbooru.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** A post a widget can show. An empty [url] means a saved post: its picture comes from the Saved collection. */
@Serializable
data class WidgetItem(val id: Long, val url: String = "")

/** The settings of one placed widget, plus where it currently is in its pictures. */
@Serializable
data class WidgetConfig(
    val source: String = "foryou",     // all, foryou, saved, favorites, tags
    val tags: String = "",
    val cols: Int = 1,
    val rows: Int = 1,
    val random: Boolean = false,       // random pictures on refresh instead of the next ones
    val arrows: Boolean = true,
    val refreshSec: Long = 3600,       // 0 = only when you change it by hand
    // where it is now (cleared when the source or grid changes)
    val start: Int = 0,
    val picks: List<Int> = emptyList(),
    val fetchedAt: Long = 0,
    val drawn: String = "",
    val stepAt: Long = 0,              // when the pictures last moved on (the timer ignores ticks that come too soon)
    val dw: Int = 0,                   // size (dp) it was last drawn at
    val dh: Int = 0,
    val layout: String = "",           // the part of it that needs the layout rebuilt when it changes            // what is on screen now, so the same picture is not drawn again
)

/** The four widgets offered in the widget picker. They only differ in their starting settings. */
enum class WidgetKind(val label: String, val about: String, val provider: Class<*>, val base: WidgetConfig) {
    LARGE(
        "Large picture", "One big picture", WidgetLarge::class.java,
        WidgetConfig(source = "foryou", random = true, arrows = false, refreshSec = 86400),
    ),
    SLIDESHOW(
        "Slideshow", "Changes by itself, with arrows", WidgetSlideshow::class.java,
        WidgetConfig(source = "foryou", arrows = true, refreshSec = 300),
    ),
    WALL(
        "Photo wall", "A grid of pictures", WidgetWall::class.java,
        WidgetConfig(source = "foryou", cols = 3, rows = 3, arrows = true, refreshSec = 3600),
    ),
    SHUFFLE(
        "Saved shuffle", "A random saved post", WidgetShuffle::class.java,
        WidgetConfig(source = "saved", random = true, arrows = true, refreshSec = 3600),
    );

    companion object {
        fun of(className: String?): WidgetKind? = entries.firstOrNull { it.provider.name == className }
    }
}

class Placed(val id: Int, val kind: WidgetKind, val config: WidgetConfig)

object WidgetStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    private fun itemsFile(ctx: Context, id: Int) = File(File(ctx.applicationContext.filesDir, "widgets").apply { mkdirs() }, "$id.json")

    fun get(ctx: Context, id: Int): WidgetConfig? =
        prefs(ctx).getString("w$id", null)?.let { s -> runCatching { json.decodeFromString<WidgetConfig>(s) }.getOrNull() }

    fun put(ctx: Context, id: Int, cfg: WidgetConfig) {
        prefs(ctx).edit().putString("w$id", json.encodeToString(WidgetConfig.serializer(), cfg)).apply()
    }

    fun items(ctx: Context, id: Int): List<WidgetItem> =
        runCatching { json.decodeFromString<List<WidgetItem>>(itemsFile(ctx, id).readText()) }.getOrDefault(emptyList())

    fun putItems(ctx: Context, id: Int, items: List<WidgetItem>) {
        runCatching { itemsFile(ctx, id).writeText(json.encodeToString(kotlinx.serialization.builtins.ListSerializer(WidgetItem.serializer()), items)) }
    }

    /** How many times it was drawn without you asking, in the last [ms]. Breaks a loop if the home screen keeps asking. */
    fun recentDraws(ctx: Context, id: Int, ms: Long): Int {
        val now = System.currentTimeMillis()
        return prefs(ctx).getString("d$id", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.count { now - it < ms }
    }

    fun noteDraw(ctx: Context, id: Int) {
        val now = System.currentTimeMillis()
        val keep = prefs(ctx).getString("d$id", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < 120_000 }
        prefs(ctx).edit().putString("d$id", (keep + now).joinToString(",")).apply()
    }

    fun remove(ctx: Context, id: Int) {
        prefs(ctx).edit().remove("w$id").remove("d$id").apply()
        runCatching { itemsFile(ctx, id).delete() }
    }

    fun kindOf(ctx: Context, id: Int): WidgetKind? =
        WidgetKind.of(AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id)?.provider?.className)

    /** Every widget that is on a home screen right now. */
    fun placed(ctx: Context): List<Placed> {
        val mgr = AppWidgetManager.getInstance(ctx)
        return WidgetKind.entries.flatMap { k ->
            mgr.getAppWidgetIds(ComponentName(ctx, k.provider)).map { id -> Placed(id, k, get(ctx, id) ?: k.base) }
        }
    }
}
