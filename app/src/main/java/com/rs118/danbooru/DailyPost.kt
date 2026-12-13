package com.rs118.danbooru

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** A notification once a day with the best post (of Danbooru, or from your interests). */
object DailyPost {
    private const val CHANNEL = "daily_post"
    // two names, so the run that is going can set up the next one without cancelling itself
    private val slots = listOf("daily_post_a", "daily_post_b")

    private fun delayUntilNext(minutes: Int): Long {
        val now = Calendar.getInstance()
        val at = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (!at.after(now)) at.add(Calendar.DAY_OF_YEAR, 1)
        return at.timeInMillis - now.timeInMillis
    }

    private fun enqueue(ctx: Context, slot: Int, delayMs: Long, manual: Boolean) {
        val req = OneTimeWorkRequestBuilder<DailyPostWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putInt("slot", slot).putBoolean("manual", manual).build())
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniqueWork(if (manual) "daily_post_now" else slots[slot], ExistingWorkPolicy.REPLACE, req)
    }

    /** Sets up the next notification (or removes it when switched off). Call when the setting or the time changes. */
    fun reschedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx.applicationContext)
        slots.forEach { wm.cancelUniqueWork(it) }
        if (AppSettings.dailyPost) enqueue(ctx, 0, delayUntilNext(AppSettings.dailyMinutes), false)
    }

    /** At app start: keeps the schedule alive without moving it. */
    fun ensureScheduled(ctx: Context) {
        if (!AppSettings.dailyPost) return
        val wm = WorkManager.getInstance(ctx.applicationContext)
        val infos = slots.flatMap { runCatching { wm.getWorkInfosForUniqueWork(it).get() }.getOrDefault(emptyList()) }
        if (infos.none { !it.state.isFinished }) reschedule(ctx)
    }

    /** Sends one right away (for trying it out). */
    fun sendNow(ctx: Context) = enqueue(ctx, 0, 0, true)

    internal fun next(ctx: Context, fromSlot: Int) {
        if (AppSettings.dailyPost) enqueue(ctx, 1 - fromSlot, delayUntilNext(AppSettings.dailyMinutes), false)
    }

    private fun seenIds(prefs: android.content.SharedPreferences): List<Long> =
        prefs.getString("daily_seen", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    private suspend fun pick(prefs: android.content.SharedPreferences): Post? {
        val seen = seenIds(prefs).toSet()
        val queries = buildList {
            if (AppSettings.dailyMode == 1) {
                Interests.visible().filter { it.enabled }.sortedByDescending { Interests.weight(it) }
                    .take(5).shuffled().forEach { add("${it.tag} order:score") }
            }
            add("order:score age:<1d")
            add("order:rank")
        }
        for (q in queries) {
            val list = try {
                DanbooruApi.posts(q, 1, 40)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            list.firstOrNull { it.usable && AppSettings.allows(it.rating) && it.id !in seen }?.let { return it }
        }
        return null
    }

    private fun bitmap(file: File): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var sample = 1
        while (o.outWidth / sample > 1100 || o.outHeight / sample > 1100) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Finds the post and shows the notification. Returns false when nothing could be shown. */
    internal suspend fun send(app: Context): Boolean {
        val nm = app.getSystemService(NotificationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val prefs = app.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        val post = pick(prefs) ?: return false
        var pic: Bitmap? = null
        val url = if (post.isVideo) post.gridUrl else post.largeUrl ?: post.gridUrl
        if (url != null) {
            val tmp = File(app.cacheDir, "daily.part")
            try {
                DanbooruApi.download(url, tmp, 0)
                pic = withContext(Dispatchers.IO) { bitmap(tmp) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // the text alone is still worth showing
            } finally {
                tmp.delete()
            }
        }
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily top post", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = Intent(app, MainActivity::class.java)
            .putExtra("open_daily", post.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = PendingIntent.getActivity(app, 7, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = "${post.title} · score ${post.score}"
        val b = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle(if (AppSettings.dailyMode == 1) "Picked for you" else "Top post today")
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
        if (pic != null) b.setLargeIcon(pic).setStyle(NotificationCompat.BigPictureStyle().bigPicture(pic).bigLargeIcon(null as Bitmap?))
        nm.notify(7, b.build())
        prefs.edit().putString("daily_seen", (listOf(post.id) + seenIds(prefs)).take(100).joinToString(",")).apply()
        return true
    }
}

class DailyPostWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        AppSettings.init(app); Blocklist.init(app); Session.init(app); Interests.init(app)
        val manual = inputData.getBoolean("manual", false)
        val slot = inputData.getInt("slot", 0)
        if (!manual && !AppSettings.dailyPost) return Result.success()
        try {
            DailyPost.send(app)
        } finally {
            if (!manual) DailyPost.next(app, slot)
        }
        return Result.success()
    }
}
