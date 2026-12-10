package com.rs118.danbooru.ui

import com.rs118.danbooru.mediaCount
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.Interest
import com.rs118.danbooru.Blocklist
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library
import com.rs118.danbooru.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun RecommendationsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    val suggestions = rememberTagSuggestions(input).take(6)
    val learning = AppSettings.learn
    var confirm by remember { mutableStateOf<Removal?>(null) }

    fun addTyped() {
        val t = input.asTag()
        if (t.isEmpty()) return
        input = ""
        scope.launch {
            val cat = try {
                DanbooruApi.tagCategory(t)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            Interests.add(t, cat ?: 0)
        }
    }

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Recommendations", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 40.dp)) {
            item {
                SwitchRow("Learn from my activity", "Master switch for everything below", learning) {
                    AppSettings.changeLearn(it)
                }
                SwitchRow("Use saved images", "${mediaCount(Library.posts)} saved, shaping For You", AppSettings.useSaved, learning) {
                    AppSettings.changeUseSaved(it)
                }
                SwitchRow(
                    "Use favorite images",
                    if (Session.loggedIn) "Your newest Danbooru favorites shape For You" else "Log in to use your Danbooru favorites",
                    AppSettings.useFavorites, learning,
                ) {
                    AppSettings.changeUseFavorites(it)
                }
                SwitchRow("Use search images", "Tags you search for shape For You", AppSettings.useSearch, learning) {
                    AppSettings.changeUseSearch(it)
                }
                SwitchRow("Explore tags", "Show a few random popular tags for variety in the top bar and For You", AppSettings.exploreChips, learning) {
                    AppSettings.changeExploreChips(it)
                }
                var blockDialog by remember { mutableStateOf(false) }
                TextButton(onClick = { blockDialog = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text("Blocked tags (${Blocklist.tags.size})", fontWeight = FontWeight.Bold)
                }
                if (blockDialog) AlertDialog(
                    onDismissRequest = { blockDialog = false },
                    title = { Text("Blocked tags") },
                    text = {
                        if (Blocklist.tags.isEmpty()) Text("Nothing blocked. Long press a tag and choose Add to blocklist. Posts with a blocked tag, and the tag itself, are hidden everywhere.")
                        else Column(Modifier.verticalScroll(rememberScrollState())) {
                            Blocklist.tags.toList().forEach { t ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.replace('_', ' '), Modifier.weight(1f))
                                    TextButton(onClick = { Blocklist.remove(t) }) { Text("Unblock") }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { blockDialog = false }) { Text("Done") } },
                )
                TextButton(
                    onClick = { Interests.relearn { Library.toast(it) } },
                    enabled = learning && !Interests.relearning,
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) { Text(if (Interests.relearning) "Relearning…" else "Relearn", fontWeight = FontWeight.Bold) }
                Text(
                    "Tags that appear in your saved and favorite posts far more than on Danbooru overall rank highest, whatever their type. Higher intensity means more of that tag in For You.",
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = Muted,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    enabled = learning,
                    placeholder = { Text("Add a tag, e.g. frieren") },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addTyped() }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            items(if (learning) suggestions else emptyList(), key = { "s:" + it.value }) { s ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        Interests.add(s.value, s.category)
                        input = ""
                    }.padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.label.ifBlank { s.value.replace('_', ' ') }, Modifier.weight(1f), color = categoryColor(s.category), fontSize = 16.sp)
                    Text("Add", color = PinRed, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Text(
                    "Your tags (${Interests.visible().size})",
                    Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Muted,
                )
                if (Interests.visible().isEmpty()) {
                    Text(
                        "Nothing yet. Save or favorite a few posts, search, or add tags above.",
                        Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Muted,
                    )
                }
            }
            items(Interests.visible().sortedByDescending { Interests.weight(it) }, key = { "i:" + it.tag }) { i ->
                InterestRow(i, learning)
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = learning, onClick = { confirm = Removal.Learned }) { Text("Remove learned tags") }
                    TextButton(enabled = learning, onClick = { confirm = Removal.All }) { Text("Remove all") }
                }
            }
        }
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(what.title) },
            text = { Text(what.text) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (what == Removal.All) Interests.clearAll() else Interests.removeLearned()
                    Library.toast(what.done)
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

private enum class Removal(val title: String, val text: String, val done: String) {
    Learned(
        "Remove learned tags?",
        "Tags learned from your activity are removed, and what you have saved, favorited and searched so far stops counting. Tags you added or set yourself stay.",
        "Learned tags removed",
    ),
    All("Remove all tags?", "Every recommendation tag is removed, including the ones you added or set yourself.", "All tags removed"),
}

@Composable
private fun InterestRow(i: Interest, active: Boolean) {
    Column(Modifier.fillMaxWidth().alpha(if (active) 1f else 0.4f).padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(i.tag.replace('_', ' '), color = categoryColor(i.category), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    categoryName(i.category) + " · " + (if (i.manual) "added by you" else if (i.userSet) "set by you" else if (i.boosts > 0) "see more" else "learned"),
                    fontSize = 12.sp, color = Muted,
                )
            }
            Switch(checked = i.enabled, onCheckedChange = { Interests.toggle(i.tag) }, enabled = active)
            IconButton(onClick = { Interests.remove(i.tag) }, enabled = active) { Icon(Icons.Filled.Close, "Delete") }
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Intensity", fontSize = 13.sp, color = Muted)
            (1..5).forEach { n ->
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .background(if (n <= i.intensity) PinRed else PinGray)
                        .clickable(enabled = active) { Interests.setIntensity(i.tag, n) },
                    Alignment.Center,
                ) { Text("$n", color = if (n <= i.intensity) OnAccent else TextColor, fontSize = 13.sp) }
            }
        }
    }
}
