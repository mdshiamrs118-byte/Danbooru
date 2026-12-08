package com.example.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.danbooru.AppSettings
import com.example.danbooru.DanbooruApi
import com.example.danbooru.Interest
import com.example.danbooru.Interests
import com.example.danbooru.Library
import com.example.danbooru.Session
import com.example.danbooru.TagSuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun catColor(c: Int) = when (c) {
    1 -> Color(0xFFC00004); 3 -> Color(0xFFA800AA); 4 -> Color(0xFF00AB2C); 5 -> Color(0xFFD97B00)
    else -> Color(0xFF0075F8)
}

@Composable
fun RecommendationsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<TagSuggestion>>(emptyList()) }
    val learning = AppSettings.learn

    LaunchedEffect(input) {
        val q = input.trim().replace(Regex("\\s+"), "_")
        if (q.isBlank()) { suggestions = emptyList(); return@LaunchedEffect }
        delay(250)
        suggestions = try {
            DanbooruApi.suggest(q).take(6)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addTyped() {
        val t = input.trim().replace(Regex("\\s+"), "_")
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

    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Recommendations", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 40.dp)) {
            item {
                SwitchRow("Learn from my activity", "Master switch for everything below", learning) {
                    AppSettings.changeLearn(it)
                }
                SwitchRow("Use saved images", "${Library.posts.size} saved images shape For You", AppSettings.useSaved, learning) {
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
                TextButton(
                    onClick = { Interests.relearn { Library.toast(it) } },
                    enabled = learning && !Interests.relearning,
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) { Text(if (Interests.relearning) "Relearning…" else "Relearn", fontWeight = FontWeight.Bold) }
                Text(
                    "Tags that appear in your images far more than on Danbooru overall rank highest, whatever their type. Higher intensity means more of that tag in For You.",
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = Color.Gray,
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
                    Text(s.label.ifBlank { s.value.replace('_', ' ') }, Modifier.weight(1f), color = catColor(s.category), fontSize = 16.sp)
                    Text("Add", color = PinRed, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Text(
                    "Your tags (${Interests.visible().size})",
                    Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray,
                )
                if (Interests.visible().isEmpty()) {
                    Text(
                        "Nothing yet. Save or favorite a few images, search, or add tags above.",
                        Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Color.Gray,
                    )
                }
            }
            items(Interests.visible().sortedByDescending { Interests.weight(it) }, key = { "i:" + it.tag }) { i ->
                InterestRow(i, learning)
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = learning, onClick = { Interests.removeLearned(); Library.toast("Learned tags removed") }) { Text("Remove learned tags") }
                    TextButton(enabled = learning, onClick = { Interests.clearAll(); Library.toast("All tags removed") }) { Text("Remove all") }
                }
            }
        }
    }
}

@Composable
private fun InterestRow(i: Interest, active: Boolean) {
    Column(Modifier.fillMaxWidth().alpha(if (active) 1f else 0.4f).padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(i.tag.replace('_', ' '), color = catColor(i.category), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    Interests.catName(i.category) + " · " + (if (i.manual) "added by you" else if (i.userSet) "set by you" else if (i.boosts > 0) "see more" else "learned"),
                    fontSize = 12.sp, color = Color.Gray,
                )
            }
            Switch(checked = i.enabled, onCheckedChange = { Interests.toggle(i.tag) }, enabled = active)
            IconButton(onClick = { Interests.remove(i.tag) }, enabled = active) { Icon(Icons.Filled.Close, "Delete") }
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Intensity", fontSize = 13.sp, color = Color.Gray)
            (1..5).forEach { n ->
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .background(if (n <= i.intensity) PinRed else PinGray)
                        .clickable(enabled = active) { Interests.setIntensity(i.tag, n) },
                    Alignment.Center,
                ) { Text("$n", color = if (n <= i.intensity) Color.White else Color.Black, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            Text(desc, fontSize = 13.sp, color = Color.Gray)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
