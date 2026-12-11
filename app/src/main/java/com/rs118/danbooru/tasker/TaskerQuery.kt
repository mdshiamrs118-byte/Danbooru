package com.rs118.danbooru.tasker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle

/** Tasker asks "does this event match my condition?"; the answer carries the variables. */
class TaskerQuery : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.twofortyfouram.locale.intent.action.QUERY_CONDITION") return
        if (!isOrderedBroadcast) return
        val data = intent.getBundleExtra(TaskerEvents.PASS_DATA)
        val cfg = intent.getBundleExtra(TaskerEditActivity.BUNDLE)
        if (data == null || cfg == null) { resultCode = UNKNOWN; return }
        val type = cfg.getString("event", "favorite")
        val onFinish = cfg.getString("on_finish", "false") == "true"
        val match = data.getString("type") == type && when (type) {
            "download" -> data.getString("phase") == if (onFinish) "finish" else "start"
            else -> true
        }
        if (!match) { resultCode = UNSATISFIED; return }
        val vars = Bundle().apply {
            putString("%dan_event", if (type == "download") "download_" + data.getString("phase") else "favorite_added")
            putString("%dan_id", data.getString("id", ""))
            putString("%dan_tags", data.getString("tags", ""))
            putString("%dan_artist", data.getString("artist", ""))
            putString("%dan_character", data.getString("character", ""))
            putString("%dan_rating", data.getString("rating", ""))
            putString("%dan_url", data.getString("url", ""))
            putString("%dan_file", data.getString("file", ""))
        }
        setResultExtras(Bundle().apply { putBundle("net.dinglisch.android.tasker.extras.VARIABLES", vars) })
        resultCode = SATISFIED
    }

    companion object {
        const val SATISFIED = 16
        const val UNSATISFIED = 17
        const val UNKNOWN = 18
    }
}
