package com.rs118.danbooru

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The download queue: at most [AppSettings.maxDownloads] run at once, the rest wait their turn. */
object Downloads {
    class Task(val post: Post, knownSize: Long, internal val finished: (Boolean) -> Unit) {
        var running by mutableStateOf(false)
        internal var job: Job? = null
        internal var cancelled = false
        var done by mutableStateOf(0L)          // bytes received
        var total by mutableStateOf(knownSize)  // 0 = unknown
        var speed by mutableStateOf(0L)         // bytes per second
        internal var sampled = 0L

        /** 0..1, or -1 while waiting or when the size is unknown. */
        val fraction: Float
            get() = if (running && total > 0 && done > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f
    }

    /** A download that did not finish; stays here until retried or dismissed. */
    class Failed(val post: Post)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private var file: File? = null
    val failed = mutableStateListOf<Failed>()
    /** True while a cancelled download reports back, so callers don't show "failed". */
    @Volatile var quiet = false
        private set
    /** Set by [Library]: queues a post again. */
    var retryHandler: (Post) -> Unit = {}

    /** Posts that were still waiting when the app was last closed. */
    fun init(ctx: Context): List<Post> {
        file = File(ctx.applicationContext.filesDir, "download_queue.json")
        return runCatching { json.decodeFromString(ListSerializer(Post.serializer()), file!!.readText()) }.getOrDefault(emptyList())
    }

    private fun persist() {
        val f = file ?: return
        runCatching { f.writeText(json.encodeToString(ListSerializer(Post.serializer()), tasks.map { it.post })) }
    }

    fun cancel(t: Task) {
        t.cancelled = true
        if (t.running) t.job?.cancel()
        else if (tasks.remove(t)) { quiet = true; try { t.finished(false) } finally { quiet = false }; persist() }
    }

    fun cancelAll() = tasks.toList().forEach(::cancel)

    fun retry(f: Failed) { failed.remove(f); retryHandler(f.post) }
    fun retryAll() = failed.toList().forEach(::retry)
    fun dismiss(f: Failed) { failed.remove(f) }
    private var meter: Job? = null

    /** Running and waiting downloads, in the order they were asked for. */
    val tasks = mutableStateListOf<Task>()

    /** Does the actual download of one post; reports (bytes so far, total) and returns success. */
    lateinit var worker: suspend (Post, (Long, Long) -> Unit) -> Boolean

    fun task(id: Long): Task? = tasks.firstOrNull { it.post.id == id }

    /** Queues [post]. False when it is already in the queue. */
    fun add(post: Post, knownSize: Long, finished: (Boolean) -> Unit): Boolean {
        if (task(post.id) != null) return false
        failed.removeAll { it.post.id == post.id }
        tasks.add(Task(post, knownSize, finished))
        persist()
        pump()
        return true
    }

    /** Starts waiting downloads while there are free slots. */
    fun pump() {
        while (tasks.count { it.running } < AppSettings.maxDownloads) {
            val next = tasks.firstOrNull { !it.running } ?: break
            start(next)
        }
    }

    private fun start(t: Task) {
        t.running = true
        measureSpeed()
        t.job = scope.launch {
            var ok = false
            try {
                ok = worker(t.post) { done, total ->
                    t.done = done
                    if (total > 0) t.total = total
                }
            } finally {
                tasks.remove(t)
                if (!ok && !t.cancelled) failed.add(Failed(t.post))
                persist()
                quiet = t.cancelled
                try { t.finished(ok) } finally { quiet = false }
                pump()
            }
        }
    }

    /** Samples every running download twice a second, so a stalled one drops towards 0. */
    private fun measureSpeed() {
        if (meter?.isActive == true) return
        meter = scope.launch {
            var last = System.currentTimeMillis()
            while (isActive && tasks.isNotEmpty()) {
                delay(500)
                val now = System.currentTimeMillis()
                val ms = (now - last).coerceAtLeast(1)
                last = now
                tasks.filter { it.running }.forEach { t ->
                    val current = (t.done - t.sampled).coerceAtLeast(0) * 1000 / ms
                    t.sampled = t.done
                    t.speed = if (t.speed == 0L) current else (t.speed * 2 + current * 3) / 5   // smoothed
                }
            }
        }
    }
}
