package com.example.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.danbooru.DanbooruApi
import com.example.danbooru.HistoryStore
import com.example.danbooru.TagSuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private fun catColor(c: Int) = when (c) {
    1 -> tagColor(0xFFC00004)   // artist
    3 -> tagColor(0xFFA800AA)   // copyright
    4 -> tagColor(0xFF00AB2C)   // character
    5 -> tagColor(0xFFD97B00)   // meta
    else -> tagColor(0xFF0075F8) // general
}

private fun Long.short(): String = when {
    this >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", this / 1_000_000.0)
    this >= 1_000 -> "${this / 1_000}k"
    else -> toString()
}

/** Typed text -> one tag: spaces become underscores (keeps a leading '-'). */
private fun String.asTag(): String = trim().replace(Regex("\\s+"), "_")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(history: HistoryStore, onSearch: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    val chips = remember { mutableStateListOf<String>() }
    var suggestions by remember { mutableStateOf<List<TagSuggestion>>(emptyList()) }
    val focus: FocusManager = LocalFocusManager.current

    LaunchedEffect(input) {
        val q = input.asTag().removePrefix("-")
        if (q.isBlank()) { suggestions = emptyList(); return@LaunchedEffect }
        delay(250)   // wait for a pause in typing
        suggestions = try {
            DanbooruApi.suggest(q)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun go(query: String) {
        if (query.isBlank()) return
        history.add(query)
        focus.clearFocus()
        onSearch(query)
    }

    fun submit() {
        val typed = input.asTag()
        go((chips + listOfNotNull(typed.ifBlank { null })).joinToString(" "))
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text("Search tags or post ID") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (input.isNotEmpty() || chips.isNotEmpty()) {
                    IconButton(onClick = { input = ""; chips.clear() }) { Icon(Icons.Filled.Close, "Clear") }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            modifier = Modifier.fillMaxWidth(),
        )

        if (chips.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.toList().forEach { c ->
                    Row(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                            .clickable { chips.remove(c) }.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.replace('_', ' '), fontSize = 14.sp)
                        Icon(Icons.Filled.Close, "Remove", Modifier.padding(start = 6.dp).size(16.dp))
                    }
                }
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp)) {
            if (input.isBlank()) {
                if (history.items.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent searches", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { history.clear() }) { Text("Clear all") }
                        }
                    }
                }
                items(history.items.toList(), key = { it }) { q ->
                    Row(
                        Modifier.fillMaxWidth().clickable { go(q) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.History, null, Modifier.padding(horizontal = 8.dp), tint = Muted)
                        Text(
                            q.split(' ').joinToString(" · ") { it.replace('_', ' ') },
                            Modifier.weight(1f), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { history.remove(q) }) { Icon(Icons.Filled.Close, "Remove", Modifier.size(20.dp)) }
                    }
                }
            } else {
                items(suggestions, key = { it.value }) { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val prefix = if (input.trim().startsWith("-")) "-" else ""
                            chips.add(prefix + s.value)
                            input = ""
                        }.padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            s.label.ifBlank { s.value.replace('_', ' ') },
                            Modifier.weight(1f), color = catColor(s.category), fontSize = 17.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(s.postCount.short(), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}
