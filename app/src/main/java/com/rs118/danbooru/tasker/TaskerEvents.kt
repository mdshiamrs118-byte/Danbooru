package com.rs118.danbooru.tasker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.rs118.danbooru.*
import java.io.File

/** Tells Tasker that something happened in the app (a favorite was added, a download started or finished). */
object TaskerEvents {
    @Volatile var app: Context? = null
    private var counter = 0

    const val PASS_DATA = "net.dinglisch.android.tasker.extras.PASS_THROUGH_DATA"
    const val PASS_ID = "net.dinglisch.android.tasker.extras.PASS_THROUGH_MESSAGE_ID"

    /** [type] = favorite or download, [phase] = added / start / finish. Does nothing while the plug-in is off. */
    fun fire(type: String, phase: String, p: Post) {
        val ctx = app ?: return
        if (!AppSettings.tasker) return
        runCatching {
            val data = Bundle().apply {
                putString("type", type); putString("phase", phase)
                putString("id", p.id.toString())
                putString("tags", p.general.trim())
                putString("artist", p.artist.trim())
                putString("character", p.character.trim())
                putString("rating", p.rating)
                putString("url", "https://danbooru.donmai.us/posts/${p.id}")
                (Library.local(p.id) as? File)?.let { putString("file", it.path) }
            }
            val i = Intent("net.dinglisch.android.tasker.ACTION_REQUEST_QUERY")
                .setPackage("net.dinglisch.android.taskerm")
                .putExtra("net.dinglisch.android.tasker.extras.ACTIVITY_CLASS_NAME", TaskerEventEditActivity::class.java.name)
                .putExtra(PASS_DATA, data)
                .putExtra(PASS_ID, synchronized(this) { ++counter })
            ctx.sendBroadcast(i)
        }
    }
}
