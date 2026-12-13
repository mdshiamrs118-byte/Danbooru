package com.rs118.danbooru.ui

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.rs118.danbooru.Actions
import com.rs118.danbooru.Blocklist
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library

/** What a long press on a tag offers. [category] is the Danbooru category number of the tag. */
@Composable
fun TagMenu(tag: String, category: Int, expanded: Boolean, onDismiss: () -> Unit, extra: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    var about by remember { mutableStateOf(false) }
    if (about) TagAboutDialog(tag, category, null) { about = false }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        extra()
        DropdownMenuItem(text = { Text("About this tag") }, onClick = { onDismiss(); about = true })
        DropdownMenuItem(text = { Text("Copy") }, onClick = { onDismiss(); Actions.copyTag(ctx, tag) })
        DropdownMenuItem(text = { Text("Add to recommendations") }, onClick = {
            onDismiss()
            Blocklist.remove(tag)       // asking for a tag you blocked lifts the block
            Interests.add(tag, category)
            Library.toast("Added to recommendations")
        })
        if (Blocklist.has(tag)) {
            DropdownMenuItem(text = { Text("Remove from blocklist") }, onClick = { onDismiss(); Blocklist.remove(tag); Library.toast("Unblocked") })
        } else {
            DropdownMenuItem(text = { Text("Add to blocklist") }, onClick = { onDismiss(); Blocklist.add(tag); Library.toast("Added to blocklist") })
        }
    }
}
