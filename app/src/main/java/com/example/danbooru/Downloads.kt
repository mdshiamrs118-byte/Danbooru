package com.example.danbooru

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
        var done by mutableStateOf(0L)          // bytes received
        var total by mutableStateOf(knownSize)  // 0 = unknown
        var speed by mutableStateOf(0L)         // bytes per second
        internal var sampled = 0L

        /** 0..1, or -1 while waiting or when the size is unknown. */
        val fraction: Float
            get() = if (running && total > 0 && done > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var meter: Job? = null

    /** Running and waiting downloads, in the order they were asked for. */
    val tasks = mutableStateListOf<Task>()

    /** Does the actual download of one post; reports (bytes so far, total) and returns success. */
    lateinit var worker: suspend (Post, (Long, Long) -> Unit) -> Boolean

    fun task(id: Long): Task? = tasks.firstOrNull { it.post.id == id }

    /** Queues [post]. False when it is already in the queue. */
    fun add(post: Post, knownSize: Long, finished: (Boolean) -> Unit): Boolean {
        if (task(post.id) != null) return false
        tasks.add(Task(post, knownSize, finished))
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
        scope.launch {
            var ok = false
            try {
                ok = worker(t.post) { done, total ->
                    t.done = done
                    if (total > 0) t.total = total
                }
            } finally {
                tasks.remove(t)
                t.finished(ok)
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
