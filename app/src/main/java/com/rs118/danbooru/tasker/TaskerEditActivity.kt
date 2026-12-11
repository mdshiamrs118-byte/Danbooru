package com.rs118.danbooru.tasker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.Composable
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

/** The screen Tasker opens when you add or edit a "Danbooru" action. */
class TaskerEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        val start = TaskerParams.from(intent.getBundleExtra(BUNDLE))
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { Editor(start, ::finishWith, { setResult(Activity.RESULT_CANCELED); finish() }) }
            }
        }
    }

    private fun finishWith(p: TaskerParams) {
        val out = Intent().putExtra(BUNDLE, p.toBundle()).putExtra(BLURB, p.blurb().take(120))
            .putExtra(TaskerParams.RELEVANT, TaskerParams.VARIABLES.toTypedArray())
            .putExtra("net.dinglisch.android.tasker.extras.REQUESTED_TIMEOUT", 60_000)
        setResult(Activity.RESULT_OK, out)
        finish()
    }

    companion object {
        const val BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"
        const val BLURB = "com.twofortyfouram.locale.intent.extra.BLURB"
    }
}

@Composable
private fun Editor(start: TaskerParams, save: (TaskerParams) -> Unit, cancel: () -> Unit) {
    var source by remember { mutableStateOf(start.source) }
    var tags by remember { mutableStateOf(start.tags) }
    var pick by remember { mutableStateOf(start.pick) }
    var from by remember { mutableStateOf(start.from) }
    var to by remember { mutableStateOf(start.to) }
    var count by remember { mutableStateOf(start.count) }
    var size by remember { mutableStateOf(start.size) }
    var videos by remember { mutableStateOf(start.videos) }
    var clean by remember { mutableStateOf(start.clean) }
    var name by remember { mutableStateOf(start.name) }
    fun now() = TaskerParams(source, tags, pick, from, to, count, size, videos, clean, name)
    BackHandler { save(now()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
        Text("Danbooru picture", Modifier.padding(horizontal = 24.dp), fontSize = 22.sp)
        if (!AppSettings.tasker) {
            Text(
                "The Tasker plug-in is switched off in the app. Turn it on in Danbooru > Settings, or the action will fail.",
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
            )
        }

        SectionHeader("Pull from")
        Chips(listOf("tags" to "Tags", "home" to "All", "foryou" to "For You", "saved" to "Saved", "favorites" to "Favorites"), source) { source = it }
        if (source == "tags") Field("Tags (space separated)", tags) { tags = it }

        SectionHeader("Which ones")
        Chips(listOf("random" to "Random", "first" to "First", "last" to "Last", "range" to "No. range"), pick) { pick = it }
        if (pick == "range") {
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("From No.", from, Modifier.weight(1f)) { from = it }
                Field("To No.", to, Modifier.weight(1f)) { to = it }
            }
            Text("Numbers count from the newest (No. 1) as the app lists them. Up to 20 pictures.", Modifier.padding(horizontal = 24.dp), fontSize = 13.sp)
        } else {
            Field("How many (1-20)", count) { count = it }
            Text(
                if (pick == "last") "Last = the oldest ones." else if (pick == "first") "First = the newest ones." else "A different set every time.",
                Modifier.padding(horizontal = 24.dp), fontSize = 13.sp,
            )
        }

        SectionHeader("Picture size")
        Text("Tiny 180 px, Small 360 px, Medium 720 px, Large about 850 px, Original = the full file.", Modifier.padding(horizontal = 24.dp), fontSize = 13.sp)
        Chips(listOf("tiny" to "Tiny", "preview" to "Small", "medium" to "Medium", "large" to "Large", "original" to "Original"), size) { size = it }

        SectionHeader("File name")
        Field("Rename to (blank = original name)", name) { name = it }
        Text(
            "One picture becomes name.jpg; several become name(1).jpg, name(2).jpg ... The file type is added for you.",
            Modifier.padding(horizontal = 24.dp), fontSize = 13.sp,
        )

        SwitchRow("Include videos", "Off = pictures only", videos) { videos = it }
        SwitchRow("Delete the previous pictures", "Removes what this plug-in pulled before, so they don't pile up", clean) { clean = it }

        Text("Pictures are put in Pictures/DanbooruTasker.", Modifier.padding(horizontal = 24.dp, vertical = 12.dp), fontSize = 13.sp)
        SectionHeader("Output variables")
        VariableList(TaskerParams.VARIABLES)
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = cancel, Modifier.weight(1f)) { Text("Cancel") }
            Button(onClick = { save(now()) }, Modifier.weight(1f)) { Text("Save") }
        }
    }
}

@Composable
private fun Chips(options: List<Pair<String, String>>, value: String, set: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (k, l) -> Choice(l, value == k) { set(k) } }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier, set: (String) -> Unit) {
    OutlinedTextField(
        value, set, modifier.then(if (modifier == Modifier) Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp) else Modifier.padding(vertical = 6.dp)),
        label = { Text(label) }, singleLine = true,
    )
}

/** Every variable the action fills in, like Tasker's own "Output Variables" list. */
@Composable
internal fun VariableList(entries: List<String>) {
    entries.forEachIndexed { i, e ->
        val (name, label, desc) = e.split('\n').let { Triple(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(name, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("${(i + 1).toString().padStart(2, '0')}. $label", fontSize = 14.sp)
            Text(desc, fontSize = 13.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }
    }
}
