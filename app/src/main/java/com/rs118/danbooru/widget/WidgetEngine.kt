package com.rs118.danbooru.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Blocklist
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.FeedViewModel
import com.rs118.danbooru.Favorites
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library
import com.rs118.danbooru.MainActivity
import com.rs118.danbooru.Post
import com.rs118.danbooru.R
import com.rs118.danbooru.Session
import com.rs118.danbooru.gridUrl
import com.rs118.danbooru.isVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Does the work behind every widget: gets the posts, picks which to show, draws them and sets the next refresh. */
object WidgetEngine {
    const val ACTION_STEP = "com.rs118.danbooru.widget.STEP"
    const val ACTION_TICK = "com.rs118.danbooru.widget.TICK"
    const val MIN_REFRESH_SEC = 5L
    private const val STALE_MS = 3L * 3600_000     // the list of posts is fetched again after this long
    private const val WANT = 60                    // posts kept per widget

    /** The app's settings, for when a widget wakes the app up without opening it. */
    fun initApp(ctx: Context) {
        AppSettings.init(ctx)
        Interests.init(ctx)
        Blocklist.init(ctx)
        Session.init(ctx)
        Library.init(ctx)
        Favorites.init(ctx)
    }

    /**
     * [step]: 0 the system asked for a redraw, 1 next, -1 back, 2 the timer went off (same as next, or random),
     * 3 resized (draws only if the size really changed), 4 you saved the settings (always draws).
     */
    fun enqueue(ctx: Context, id: Int, step: Int) {
        val req = OneTimeWorkRequestBuilder<WidgetWorker>().setInputData(workDataOf("id" to id, "step" to step)).build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork("widget-$id", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Resizing sends many size changes in a row. Only the last one is drawn, a moment after you let go. */
    fun enqueueResize(ctx: Context, id: Int) {
        val req = OneTimeWorkRequestBuilder<WidgetWorker>()
            .setInputData(workDataOf("id" to id, "step" to 3))
            .setInitialDelay(700, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork("widget-resize-$id", ExistingWorkPolicy.REPLACE, req)
    }

    private val locks = java.util.concurrent.ConcurrentHashMap<Int, kotlinx.coroutines.sync.Mutex>()

    fun forget(ctx: Context, id: Int) {
        cancelAlarm(ctx, id)
        WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork("widget-$id")
        WidgetStore.remove(ctx, id)
    }

    suspend fun update(ctx: Context, id: Int, step: Int) {
        locks.getOrPut(id) { kotlinx.coroutines.sync.Mutex() }.withLock { updateLocked(ctx, id, step) }
    }

    private suspend fun updateLocked(ctx: Context, id: Int, step: Int) {
        initApp(ctx)
        val cfg0 = WidgetStore.get(ctx, id) ?: return
        val cells = (cfg0.cols * cfg0.rows).coerceAtLeast(1)
        val now = System.currentTimeMillis()
        // loop breakers: a tick that comes too soon after the last move is a duplicate, and the home screen
        // asking again and again for a redraw is answered only a few times a minute
        if (step == 2 && cfg0.refreshSec > 0 && now - cfg0.stepAt < max(cfg0.refreshSec, MIN_REFRESH_SEC) * 700) {
            schedule(ctx, id, cfg0)
            return
        }
        if ((step == 0 || step == 3) && WidgetStore.recentDraws(ctx, id, 60_000) >= 4) return
        val keep = step == 0 || step == 3 || step == 4
        var items = WidgetStore.items(ctx, id)
        var start = cfg0.start
        var fetchedAt = cfg0.fetchedAt
        var message: String? = null

        if (cfg0.source == "saved") {
            Library.awaitReady()
            items = Library.posts.map { WidgetItem(it.id) }
        } else {
            val wrapped = (step == 1 || step == 2) && !cfg0.random && items.isNotEmpty() && start + cells >= items.size
            if (items.isEmpty() || now - fetchedAt > STALE_MS || wrapped) {
                try {
                    items = fetch(cfg0, cells).also { WidgetStore.putItems(ctx, id, it) }
                    fetchedAt = now
                    if (wrapped) start = -cells        // the step below brings it to the first picture again
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (items.isEmpty()) message = e.message ?: "Couldn't load pictures"
                }
            }
        }

        val n = items.size
        var picks = cfg0.picks
        if (n == 0) {
            picks = emptyList()
            if (message == null) message = if (cfg0.source == "saved") "Nothing saved yet" else "No pictures found"
        } else {
            val need = min(cells, n)
            val valid = picks.size == need && picks.all { it in 0 until n }
            if (cfg0.random) {
                if (!keep || !valid) picks = (0 until n).shuffled().take(need)
            } else if (!keep || !valid) {
                val s = Math.floorMod(start + if (step == 1 || step == 2) cells else if (step == -1) -cells else 0, n)
                start = s
                picks = List(need) { (s + it) % n }
            }
        }

        var cfg = cfg0.copy(start = start, picks = picks, fetchedAt = fetchedAt, stepAt = if (step == 1 || step == 2 || step == -1) now else cfg0.stepAt)
        // the same pictures at the same size are not drawn again (that makes the widget blink)
        val layoutSig = layoutSignature(ctx, id, cfg)
        val sig = layoutSig + "|" + cfg.picks.mapNotNull { items.getOrNull(it)?.id } + "|" + message
        // (step 0 always draws: the home screen forgets what it shows when a widget is added or reloaded)
        val (w, h) = sizeDp(ctx, id)
        val sameSize = cfg.dw > 0 && kotlin.math.abs(w - cfg.dw) <= cfg.dw * 0.15 && kotlin.math.abs(h - cfg.dh) <= cfg.dh * 0.15
        if (step == 3 && cfg.drawn == sig && sameSize) {
            WidgetStore.put(ctx, id, cfg)
            schedule(ctx, id, cfg)
            return
        }
        try {
            draw(ctx, id, cfg, items, message)
            cfg = cfg.copy(drawn = sig, layout = layoutSig, dw = w, dh = h)
            if (step == 0 || step == 3) WidgetStore.noteDraw(ctx, id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            showError(ctx, id, e)
            cfg = cfg.copy(drawn = "", layout = "")
        }
        WidgetStore.put(ctx, id, cfg)
        schedule(ctx, id, cfg)
    }

    /** Never leave the widget blank: if drawing fails, say why on the widget. */
    private fun showError(ctx: Context, id: Int, e: Throwable) {
        runCatching {
            val v = RemoteViews(ctx.packageName, R.layout.widget_root)
            WidgetIds.ROWS.forEach { v.setViewVisibility(it, View.GONE) }
            v.setViewVisibility(R.id.controls, View.GONE)
            v.setViewVisibility(R.id.empty, View.VISIBLE)
            v.setTextViewText(R.id.empty, "Couldn't draw this widget:\n${e.javaClass.simpleName}: ${e.message ?: ""}")
            AppWidgetManager.getInstance(ctx).updateAppWidget(id, v)
        }
    }

    // ---- getting the posts -------------------------------------------------------------------------------------

    private suspend fun fetch(cfg: WidgetConfig, cells: Int): List<WidgetItem> {
        val posts = when (cfg.source) {
            "foryou" -> feed("", true)
            "favorites" -> {
                val name = Session.name ?: error("Log in to use your favorites")
                feed("ordfav:${name.replace(' ', '_')}", false)
            }
            "tags" -> feed(cfg.tags, false)
            else -> feed("", false)
        }
        return posts.mapNotNull { p -> p.widgetUrl(cells)?.let { WidgetItem(p.id, it) } }.distinctBy { it.id }
    }

    /** Uses the same feed as the app, so ratings, the blocklist and For You ranking all apply. */
    private suspend fun feed(tags: String, forYou: Boolean): List<Post> = withContext(Dispatchers.Main) {
        val vm = FeedViewModel(tags, forYou)
        try {
            settle(vm)
            var rounds = 0
            while (vm.posts.size < WANT && !vm.endReached && vm.error == null && rounds < 3) {
                vm.loadMore()
                settle(vm)
                rounds++
            }
            val err = vm.error
            if (vm.posts.isEmpty() && err != null) error(err)
            vm.posts.toList()
        } finally {
            vm.close()
        }
    }

    private suspend fun settle(vm: FeedViewModel) {
        var waited = 0
        delay(50)
        while ((vm.loading || vm.refreshing) && waited < 40_000) { delay(100); waited += 100 }
    }

    /** One big picture for a 1x1 widget, the 720px one for grids. Videos show their still. */
    private fun Post.widgetUrl(cells: Int): String? {
        if (isVideo) return gridUrl
        val v = media?.variants.orEmpty()
        val order = if (cells <= 1) listOf("sample", "720x720", "360x360") else listOf("720x720", "360x360", "180x180")
        return order.firstNotNullOfOrNull { t -> v.firstOrNull { it.type == t }?.url } ?: gridUrl
    }

    private fun sizeDp(ctx: Context, id: Int): Pair<Int, Int> {
        val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(id)
        val portrait = ctx.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val w = (if (portrait) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)).takeIf { it > 0 } ?: 250
        val h = (if (portrait) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)).takeIf { it > 0 } ?: 250
        return w to h
    }

    /** What forces the layout to be set again: the grid, the arrows, the size, a reboot or an app update. */
    private fun layoutSignature(ctx: Context, id: Int, cfg: WidgetConfig): String {
        val boot = android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 0)
        val updated = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        return "${cfg.cols}x${cfg.rows}|${cfg.arrows}|$boot|$updated"
    }

    // ---- drawing -----------------------------------------------------------------------------------------------

    private suspend fun draw(ctx: Context, id: Int, cfg: WidgetConfig, items: List<WidgetItem>, message: String?) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val dm = ctx.resources.displayMetrics
        val (wDp, hDp) = sizeDp(ctx, id)
        val cols = cfg.cols.coerceIn(1, 8)
        val rows = cfg.rows.coerceIn(1, 8)
        var cw = (wDp * dm.density / cols).toInt().coerceAtLeast(16)
        var ch = (hDp * dm.density / rows).toInt().coerceAtLeast(16)
        // a widget update may hold only so many bitmap bytes, so large grids use smaller pictures
        val budget = min(dm.widthPixels.toDouble() * dm.heightPixels * 4 * 1.5 * 0.5, 5_000_000.0)
        val need = cols.toDouble() * rows * cw * ch * 4
        if (need > budget) {
            val f = sqrt(budget / need)
            cw = max(16, (cw * f).toInt()); ch = max(16, (ch * f).toInt())
        }
        val radius = 12f * dm.density * cw / max(1, (wDp * dm.density / cols).toInt())

        val shown = cfg.picks.mapNotNull { items.getOrNull(it) }
        val gate = Semaphore(4)
        val bitmaps: List<Bitmap?> = coroutineScope {
            shown.map { item -> async(Dispatchers.IO) { gate.withPermit { loadCell(ctx, item, cw, ch, radius) } } }.awaitAll()
        }

        val root = RemoteViews(ctx.packageName, R.layout.widget_root)
        for (r in 0 until 8) {
            root.setViewVisibility(WidgetIds.ROWS[r], if (r < rows) View.VISIBLE else View.GONE)
            for (c in 0 until 8) {
                val slot = WidgetIds.CELLS[r * 8 + c]
                if (r >= rows || c >= cols) { root.setViewVisibility(slot, View.GONE); continue }
                val k = r * cols + c
                val bmp = bitmaps.getOrNull(k)
                root.setViewVisibility(slot, View.VISIBLE)
                root.setImageViewBitmap(slot, bmp)
                root.setOnClickPendingIntent(slot, if (bmp != null) openPost(ctx, id * 100 + k, shown[k].id) else null)
            }
        }
        val showEmpty = shown.isEmpty() || bitmaps.all { it == null }
        root.setViewVisibility(R.id.empty, if (showEmpty) View.VISIBLE else View.GONE)
        if (showEmpty) root.setTextViewText(R.id.empty, message ?: "Couldn't load the pictures")
        root.setViewVisibility(R.id.controls, if (cfg.arrows) View.VISIBLE else View.GONE)
        root.setOnClickPendingIntent(R.id.prev, stepIntent(ctx, id, -1, id * 10 + 1))
        root.setOnClickPendingIntent(R.id.next, stepIntent(ctx, id, 1, id * 10 + 2))
        root.setOnClickPendingIntent(R.id.refresh, stepIntent(ctx, id, 1, id * 10 + 3))
        mgr.updateAppWidget(id, root)
    }

    private val cacheLock = Any()

    private suspend fun loadCell(ctx: Context, item: WidgetItem, w: Int, h: Int, radius: Float): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val src: Any? = if (item.url.isEmpty()) {
                Library.posts.firstOrNull { it.id == item.id }?.let { Library.picture(it, it.gridUrl) }
            } else item.url
            when (src) {
                is String -> {
                    val dir = File(ctx.cacheDir, "widget").apply { mkdirs() }
                    val f = File(dir, Integer.toHexString(src.hashCode()) + "_" + src.length)
                    if (!f.exists() || f.length() == 0L) {
                        val tmp = File(dir, f.name + ".part")
                        DanbooruApi.download(src, tmp)
                        synchronized(cacheLock) { tmp.renameTo(f) }
                    }
                    decode(w, h, radius) { f.inputStream() }
                }
                is File -> decode(w, h, radius) { src.inputStream() }
                is Uri -> decode(w, h, radius) { ctx.contentResolver.openInputStream(src) ?: error("unreadable") }
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Reads the picture at about the size needed, then crops it to fill w x h with rounded corners. */
    private fun decode(w: Int, h: Int, radius: Float, open: () -> InputStream): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
        val src = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        val canvas = Canvas(out)
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW) })
        canvas.drawBitmap(src, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        return out
    }

    // ---- taps and the timer ------------------------------------------------------------------------------------

    private fun openPost(ctx: Context, code: Int, postId: Long): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("danbooru://post/$postId"))
            .putExtra("open_post", postId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun stepIntent(ctx: Context, id: Int, step: Int, code: Int): PendingIntent {
        val i = Intent(ctx, WidgetActions::class.java).setAction(ACTION_STEP).putExtra("id", id).putExtra("step", step)
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun tickIntent(ctx: Context, id: Int): PendingIntent {
        val i = Intent(ctx, WidgetActions::class.java).setAction(ACTION_TICK).putExtra("id", id)
        return PendingIntent.getBroadcast(ctx, id * 10 + 4, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun cancelAlarm(ctx: Context, id: Int) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(ctx, id))
    }

    /**
     * The next automatic change. Android decides the exact moment, and it only runs while the phone is awake,
     * so very short times are not exact and nothing changes while the phone sleeps.
     */
    private fun schedule(ctx: Context, id: Int, cfg: WidgetConfig) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (cfg.refreshSec <= 0) { cancelAlarm(ctx, id); return }
        val ms = max(cfg.refreshSec, MIN_REFRESH_SEC) * 1000
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + ms, tickIntent(ctx, id))
    }
}

class WidgetWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getInt("id", 0)
        if (id != 0) WidgetEngine.update(applicationContext, id, inputData.getInt("step", 0))
        return Result.success()
    }
}
