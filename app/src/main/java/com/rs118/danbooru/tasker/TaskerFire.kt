package com.rs118.danbooru.tasker

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Tasker runs the action by sending this broadcast; the answer (variables) goes back through the result. */
class TaskerFire : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.twofortyfouram.locale.intent.action.FIRE_SETTING") return
        val params = TaskerParams.from(intent.getBundleExtra(TaskerEditActivity.BUNDLE))
        val ordered = isOrderedBroadcast
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val out = TaskerEngine.run(app, params)
            val vars = Bundle()
            out.vars.forEach { (k, v) -> vars.putString(k, v) }
            if (ordered) {
                pending.resultCode = if (out.ok) Activity.RESULT_OK else Activity.RESULT_FIRST_USER
                pending.setResultExtras(Bundle().apply {
                    putBundle("net.dinglisch.android.tasker.extras.VARIABLES", vars)
                })
            }
            runCatching { pending.finish() }
        }
    }
}
