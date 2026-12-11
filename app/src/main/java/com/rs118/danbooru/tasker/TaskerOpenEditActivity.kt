package com.rs118.danbooru.tasker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings

/** A hint with a button while "Display over other apps" is off, which Android needs to let Tasker open the app from the background. */
@androidx.compose.runtime.Composable
fun OverlayPermissionRow() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var granted by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(ctx)) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) granted = android.provider.Settings.canDrawOverlays(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (granted) return
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(
            "Android only lets Tasker open Danbooru when the app is closed if it may display over other apps. Without it, Open post can fail silently.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = {
            runCatching {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }) { Text("Allow display over other apps") }
    }
}

/** The screen Tasker opens for the "Danbooru open post" action. */
class TaskerOpenEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        val old = intent.getBundleExtra(TaskerEditActivity.BUNDLE)?.getString("open_id").orEmpty()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    var id by remember { mutableStateOf(old) }
                    fun save() {
                        val b = Bundle().apply {
                            putInt("version", 1)
                            putString("open_id", id.trim())
                            putString(TaskerParams.REPLACE, "open_id")
                        }
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(TaskerEditActivity.BUNDLE, b)
                                .putExtra(TaskerEditActivity.BLURB, "Open post ${id.trim()}".take(120)),
                        )
                        finish()
                    }
                    BackHandler { save() }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                        Text("Open post in Danbooru", Modifier.padding(horizontal = 24.dp), fontSize = 22.sp)
                        if (!AppSettings.tasker) {
                            Text(
                                "The Tasker plug-in is switched off in the app. Turn it on in Danbooru > Settings, or the action will fail.",
                                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
                            )
                        }
                        OverlayPermissionRow()
                        BackgroundHelp()
                        OutlinedTextField(
                            id, { id = it },
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                            label = { Text("Post ID (or %variable)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        )
                        Text(
                            "Opens that post in the app. A post link like https://danbooru.donmai.us/posts/123 works too. " +
                                "You can use %dan_id from the other action. If nothing opens, give Danbooru the Display over other apps permission in Android settings.",
                            Modifier.padding(horizontal = 24.dp), fontSize = 13.sp,
                        )
                        Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { setResult(Activity.RESULT_CANCELED); finish() }, Modifier.weight(1f)) { Text("Cancel") }
                            Button(onClick = { save() }, Modifier.weight(1f)) { Text("Save") }
                        }
                    }
                }
            }
        }
    }
}
