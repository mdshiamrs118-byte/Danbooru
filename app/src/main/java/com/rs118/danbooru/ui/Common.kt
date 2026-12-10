package com.rs118.danbooru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Blocklist
import com.rs118.danbooru.DanbooruApi
import com.rs118.danbooru.TagSuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// Pieces that several screens share.

/** Danbooru's color for a tag type: 0 general, 1 artist, 3 copyright, 4 character, 5 meta. */
fun categoryColor(category: Int): Color = tagColor(
    when (category) {
        1 -> 0xFFC00004
        3 -> 0xFFA800AA
        4 -> 0xFF00AB2C
        5 -> 0xFFD97B00
        else -> 0xFF0075F8
    }
)

fun categoryName(category: Int): String = when (category) {
    1 -> "Artist"; 3 -> "Copyright"; 4 -> "Character"; 5 -> "Meta"; else -> "General"
}

/** The top line of a page: back arrow, title, and anything placed after it. */
@Composable
fun TitleBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        actions()
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier.padding(start = 24.dp, top = 24.dp, bottom = 8.dp)) {
    Text(text, modifier, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Muted)
}

/** A setting with a switch; the whole line can be tapped. */
@Composable
fun SwitchRow(title: String, desc: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            if (desc != null) Text(desc, fontSize = 13.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** Typed text as one tag: spaces become underscores (a leading '-' stays). */
fun String.asTag(): String = trim().replace(Regex("\\s+"), "_")

/** Danbooru's suggestions for what is being typed, asked for after a short pause. */
@Composable
fun rememberTagSuggestions(input: String): List<TagSuggestion> {
    var suggestions by remember { mutableStateOf<List<TagSuggestion>>(emptyList()) }
    LaunchedEffect(input) {
        val q = input.asTag().removePrefix("-")
        if (q.isBlank()) { suggestions = emptyList(); return@LaunchedEffect }
        delay(250)
        suggestions = try {
            DanbooruApi.suggest(q).filter { !Blocklist.has(it.value) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    return suggestions
}
