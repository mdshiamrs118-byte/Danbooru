package com.rs118.danbooru.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle

/** What the system calls for a widget. All the work is in [WidgetEngine]. */
abstract class PictureWidget(private val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            if (WidgetStore.get(ctx, id) == null) WidgetStore.put(ctx, id, kind.base)
            WidgetEngine.enqueue(ctx, id, 0)
        }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        WidgetEngine.enqueueResize(ctx, id)       // resized: the grid stays as set, the pictures are cut to the new size
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach { WidgetEngine.forget(ctx, it) }
    }
}

class WidgetLarge : PictureWidget(WidgetKind.LARGE)
class WidgetSlideshow : PictureWidget(WidgetKind.SLIDESHOW)
class WidgetWall : PictureWidget(WidgetKind.WALL)
class WidgetShuffle : PictureWidget(WidgetKind.SHUFFLE)

/** The arrow buttons and the refresh timer. */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        if (id == 0) return
        when (intent.action) {
            WidgetEngine.ACTION_STEP -> WidgetEngine.enqueue(ctx, id, intent.getIntExtra("step", 1))
            WidgetEngine.ACTION_TICK -> WidgetEngine.enqueue(ctx, id, 2)
        }
    }
}
