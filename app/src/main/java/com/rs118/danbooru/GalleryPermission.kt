package com.rs118.danbooru

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Android 8 and 9 only let an app write to the gallery after you allow storage access. */
object GalleryPermission {
    private val waiting = ArrayList<() -> Unit>()
    /** Shows Android's question; set while the app is on screen. */
    var ask: (() -> Unit)? = null

    /** Runs [action] now, or after the question has been answered. */
    fun then(ctx: Context, needed: Boolean = true, action: () -> Unit) {
        val show = ask
        if (!needed || Build.VERSION.SDK_INT >= 29 || show == null ||
            ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        ) {
            action()
            return
        }
        waiting.add(action)
        if (waiting.size == 1) show()
    }

    /** Runs what was waiting. Without access the files simply stay inside the app. */
    fun answered(granted: Boolean) {
        if (!granted) Library.toast("No storage access, so files stay inside the app")
        val run = waiting.toList()
        waiting.clear()
        run.forEach { it() }
    }
}
