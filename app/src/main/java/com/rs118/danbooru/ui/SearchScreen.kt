package com.rs118.danbooru.ui

import com.rs118.danbooru.Interests
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.fillMaxSize
import com.rs118.danbooru.tagList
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.HistoryStore

private fun Long.short(): String = when {
    this >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", this / 1_000_000.0)
    this >= 1_000 -> "${this / 1_000}k"
    else -> toString()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(history: HistoryStore, onSearch: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    val chips = remember { mutableStateListOf<String>() }
    val suggestions = rememberTagSuggestions(input)
    val focus: FocusManager = LocalFocusManager.current

    fun go(query: String) {
        if (query.isBlank()) return
        history.add(query)
        focus.clearFocus()
        onSearch(query)
    }

    /** Puts a past search into the box (its tags become chips) so it can be changed before searching. */
    fun edit(query: String) {
        chips.clear()
        chips.addAll(query.tagList())
        input = ""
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
                if (history.pinned.isNotEmpty() || history.items.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Searches", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (history.items.isNotEmpty()) {
                                TextButton(onClick = { history.clear(); Interests.forgetSearches() }) { Text("Clear recent") }
                            }
                        }
                        Text("Swipe to delete · hold to pin", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                    }
                }
                items(history.pinned.toList(), key = { "p:$it" }) { q ->
                    HistoryRow(q, true, { go(q) }, { edit(q) }, { history.togglePin(q) }, { history.remove(q) })
                }
                items(history.items.toList(), key = { "r:$it" }) { q ->
                    HistoryRow(q, false, { go(q) }, { edit(q) }, { history.togglePin(q) }, { history.remove(q) })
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
                            Modifier.weight(1f), color = categoryColor(s.category), fontSize = 17.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(s.postCount.short(), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}

/** One past search. Tap = search, hold = pin or unpin, swipe either way = delete, arrow = move it into the search box. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(q: String, pinned: Boolean, onGo: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v != SwipeToDismissBoxValue.Settled) { onDelete(); true } else false
    })
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(PinRed), Alignment.CenterEnd) {
                Icon(Icons.Filled.Delete, "Delete", Modifier.padding(horizontal = 20.dp), tint = Color.White)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(AppBackground).combinedClickable(
                onClick = onGo,
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onPin() },
            ).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (pinned) Icons.Filled.PushPin else Icons.Filled.History, if (pinned) "Pinned" else null,
                Modifier.padding(horizontal = 8.dp), tint = if (pinned) PinRed else Muted,
            )
            Text(
                q.split(' ').joinToString(" · ") { it.replace('_', ' ') },
                Modifier.weight(1f), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onEdit) { Icon(Icons.Filled.NorthWest, "Edit this search", Modifier.size(20.dp)) }
        }
    }
}
