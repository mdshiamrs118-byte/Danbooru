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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.ui.Choice
import com.rs118.danbooru.ui.SectionHeader
import com.rs118.danbooru.ui.SwitchRow

/** The screen Tasker opens when you add or edit a "Danbooru event" trigger. */
class TaskerEventEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        val old = intent.getBundleExtra(TaskerEditActivity.BUNDLE)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    var event by remember { mutableStateOf(old?.getString("event") ?: "favorite") }
                    var onFinish by remember { mutableStateOf(old?.getString("on_finish") == "true") }
                    fun save() {
                        val b = Bundle().apply {
                            putInt("version", 1)
                            putString("event", event); putString("on_finish", onFinish.toString())
                        }
                        val blurb = if (event == "favorite") "Favorite added" else if (onFinish) "Download finished" else "Download started"
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(TaskerEditActivity.BUNDLE, b).putExtra(TaskerEditActivity.BLURB, blurb)
                                .putExtra(
                                    TaskerParams.RELEVANT,
                                    arrayOf(
                                        "%dan_event\nEvent\nfavorite_added, download_start or download_finish",
                                        "%dan_id\nPost ID\nID of the post", "%dan_tags\nTags\nTags of the post",
                                        "%dan_artist\nArtist\nArtist", "%dan_character\nCharacter\nCharacters",
                                        "%dan_rating\nRating\ng, s, q or e", "%dan_url\nPost link\nDanbooru page",
                                        "%dan_file\nFile\nSaved file path, when known",
                                    ),
                                ),
                        )
                        finish()
                    }
                    BackHandler { save() }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                        Text("Danbooru event", Modifier.padding(horizontal = 24.dp), fontSize = 22.sp)
                        if (!AppSettings.tasker) {
                            Text(
                                "The Tasker plug-in is switched off in the app. Turn it on in Danbooru > Settings, or no event will be sent.",
                                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
                            )
                        }
                        SectionHeader("Run when")
                        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice("Favorite added", event == "favorite") { event = "favorite" }
                            Choice("Download", event == "download") { event = "download" }
                        }
                        if (event == "download") {
                            SwitchRow("On finish", "On = when the download is finished. Off = as soon as you tap download.", onFinish) { onFinish = it }
                        }
                        Text(
                            "Sets %dan_event, %dan_id, %dan_tags, %dan_artist, %dan_character, %dan_rating, %dan_url and %dan_file.",
                            Modifier.padding(horizontal = 24.dp, vertical = 12.dp), fontSize = 13.sp,
                        )
                        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { setResult(Activity.RESULT_CANCELED); finish() }, Modifier.weight(1f)) { Text("Cancel") }
                            Button(onClick = { save() }, Modifier.weight(1f)) { Text("Save") }
                        }
                    }
                }
            }
        }
    }
}
