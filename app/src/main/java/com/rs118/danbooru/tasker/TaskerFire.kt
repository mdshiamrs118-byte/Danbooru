package com.rs118.danbooru.tasker

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.rs118.danbooru.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Tasker runs the action by sending this broadcast. Tasker is told at once that the answer comes later
 * ("pending"), and the variables are sent back through the completion intent when the pictures are ready.
 */
class TaskerFire : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.twofortyfouram.locale.intent.action.FIRE_SETTING") return
        val cfg = intent.getBundleExtra(TaskerEditActivity.BUNDLE)
        if (cfg?.containsKey("open_id") == true) { openPost(context.applicationContext, cfg.getString("open_id").orEmpty()); return }
        val params = TaskerParams.from(cfg)
        @Suppress("DEPRECATION")
        val completion = intent.getParcelableExtra<Intent>(COMPLETION)
        val app = context.applicationContext
        val ordered = isOrderedBroadcast

        if (completion != null) {
            if (ordered) resultCode = PENDING
            // a service keeps the app alive until the pictures are ready
            val started = runCatching {
                app.startService(
                    Intent(app, TaskerService::class.java)
                        .putExtra(TaskerEditActivity.BUNDLE, intent.getBundleExtra(TaskerEditActivity.BUNDLE))
                        .putExtra(COMPLETION, completion),
                )
            }.isSuccess
            if (!started) CoroutineScope(Dispatchers.IO).launch { complete(app, completion, TaskerEngine.run(app, params, 40_000)) }
            return
        }

        // an older Tasker that can't wait: answer within the broadcast
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val out = TaskerEngine.run(app, params)
            val vars = Bundle()
            out.vars.forEach { (k, v) -> vars.putString(k, v) }
            if (ordered) {
                pending.resultCode = if (out.ok) Activity.RESULT_OK else Activity.RESULT_FIRST_USER
                pending.setResultExtras(Bundle().apply { putBundle(VARIABLES, vars) })
            }
            runCatching { pending.finish() }
        }
    }

    /** The "open post" action: shows the post in the app. */
    private fun openPost(app: Context, text: String) {
        AppSettings.init(app)
        val id = Regex("""posts/(\d+)""").find(text)?.groupValues?.get(1)?.toLongOrNull()
            ?: text.trim().toLongOrNull()
        val error = when {
            !AppSettings.tasker -> "Tasker plug-in is off. Turn it on in Danbooru > Settings."
            id == null || id <= 0 -> "Not a post ID: $text"
            else -> runCatching {
                app.startActivity(
                    Intent(app, com.rs118.danbooru.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra("open_post", id),
                )
            }.exceptionOrNull()?.let { "Could not open the app: ${it.message}" }
        }
        if (isOrderedBroadcast) {
            resultCode = if (error == null) Activity.RESULT_OK else Activity.RESULT_FIRST_USER
            if (error != null) setResultExtras(Bundle().apply {
                putBundle(VARIABLES, Bundle().apply { putString("%errmsg", error); putString("%dan_error", error) })
            })
        }
    }

    companion object {
        const val COMPLETION = "net.dinglisch.android.tasker.extras.COMPLETION_INTENT"
        const val RESULT_CODE = "net.dinglisch.android.tasker.extras.RESULT_CODE"
        const val VARIABLES = "net.dinglisch.android.tasker.extras.VARIABLES"
        const val PENDING = Activity.RESULT_FIRST_USER + 1

        /** Sends the variables back to the Tasker action that is waiting. */
        fun complete(app: Context, completion: Intent, out: TaskerEngine.Result) {
            val vars = Bundle()
            out.vars.forEach { (k, v) -> vars.putString(k, v) }
            runCatching {
                app.sendBroadcast(
                    Intent(completion)
                        .putExtra(RESULT_CODE, if (out.ok) Activity.RESULT_OK else Activity.RESULT_FIRST_USER)
                        .putExtra(VARIABLES, vars),
                )
            }
        }
    }
}
