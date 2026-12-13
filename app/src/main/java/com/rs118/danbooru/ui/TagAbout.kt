package com.rs118.danbooru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Actions
import com.rs118.danbooru.DanbooruApi
import kotlinx.coroutines.CancellationException

/** Wiki text turned into plain text: links keep their words, headings and markup go. */
private fun wikiText(s: String): String = dtext(
    s.replace(Regex("\\[\\[([^\\]|]*)\\|([^\\]]*)\\]\\]"), "$2")
        .replace(Regex("\\[\\[([^\\]]*)\\]\\]"), "$1")
        .replace(Regex("(?m)^h[1-6]\\.\\s*"), "")
        .replace(Regex("(?m)^\\* "), "\u2022 "),
)

/** The wiki page and (for artists) the other names and links of a tag. */
@Composable
fun TagAboutDialog(tag: String, category: Int, onSearch: (() -> Unit)?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var about by remember(tag) { mutableStateOf<DanbooruApi.TagAbout?>(null) }
    var failed by remember(tag) { mutableStateOf(false) }
    LaunchedEffect(tag) {
        try { about = DanbooruApi.tagAbout(tag, category) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tag.replace('_', ' ')) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val a = about
                if (failed) Text("Couldn't load this page. Check your connection.")
                else if (a == null) CircularProgressIndicator(Modifier.padding(8.dp))
                else {
                    if (a.otherNames.isNotEmpty()) {
                        Text("Other names", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(a.otherNames.joinToString(", ") { it.replace('_', ' ') }, Modifier.padding(bottom = 8.dp))
                    }
                    if (a.group.isNotBlank()) {
                        Text("Group", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(a.group.replace('_', ' '), Modifier.padding(bottom = 8.dp))
                    }
                    if (a.urls.isNotEmpty()) {
                        Text("Links", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        a.urls.forEach { u ->
                            Text(u, Modifier.fillMaxWidth().clickable { Actions.openUrl(ctx, u) }.padding(vertical = 4.dp), fontSize = 14.sp, color = PinRed)
                        }
                    }
                    if (a.wiki.isNotBlank()) {
                        Text("Wiki", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(wikiText(a.wiki), fontSize = 15.sp)
                    } else if (a.otherNames.isEmpty() && a.urls.isEmpty() && a.group.isBlank()) {
                        Text("There is no wiki page for this tag.")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = {
            Column {
                TextButton(onClick = { Actions.openUrl(ctx, "https://danbooru.donmai.us/wiki_pages/" + android.net.Uri.encode(tag)) }) { Text("Open on the website") }
                if (onSearch != null) TextButton(onClick = { onClose(); onSearch() }) { Text("Search this tag") }
            }
        },
    )
}
