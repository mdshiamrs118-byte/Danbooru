package com.rs118.danbooru.tasker

import android.app.Service
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Does a Tasker pull in the background so the app is not stopped half way. */
class TaskerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val params = TaskerParams.from(intent?.getBundleExtra(TaskerEditActivity.BUNDLE))
        @Suppress("DEPRECATION")
        val completion = intent?.getParcelableExtra<Intent>(TaskerFire.COMPLETION)
        val app = applicationContext
        scope.launch {
            val out = TaskerEngine.run(app, params, 40_000)
            if (completion != null) TaskerFire.complete(app, completion, out)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }
}
