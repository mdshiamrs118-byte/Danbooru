package com.rs118.danbooru.ui

import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import com.rs118.danbooru.formatBytes
import com.rs118.danbooru.imageCount
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.HistoryStore
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library

@Composable
fun SettingsScreen(history: HistoryStore, onBack: () -> Unit, onRecommendations: () -> Unit) {
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            Header("Recommendations")
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onRecommendations).padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Recommendation tags (${Interests.visible().size})", fontSize = 17.sp)
                    Text("See, add, remove and set intensity for the tags behind For You", fontSize = 13.sp, color = Muted)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }

            Header("Browsing")
            Text("Grid columns", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 17.sp)
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { n -> Choice("$n", AppSettings.columns == n) { AppSettings.changeColumns(n) } }
            }
            SwitchRow("Endless scrolling", "Off shows a Load more button at the end of the home feed", AppSettings.endless) {
                AppSettings.changeEndless(it)
            }

            Header("Show ratings")
            listOf("g" to "General", "s" to "Sensitive", "q" to "Questionable", "e" to "Explicit").forEach { (r, label) ->
                SwitchRow(label, null, AppSettings.allows(r)) { AppSettings.toggleRating(r) }
            }

            Header("Slideshow")
            Text("Time per image", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 17.sp)
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 8, 10, 15).forEach { s -> Choice("${s}s", AppSettings.slideSeconds == s) { AppSettings.changeSlideSeconds(s) } }
            }
            SwitchRow("Loop", "Start again from the first image at the end", AppSettings.slideLoop) { AppSettings.changeSlideLoop(it) }

            Header("Downloads")
            SwitchRow("Copy to gallery", "Keep new downloads in Pictures/Danbooru (videos: Movies/Danbooru) instead of inside the app", AppSettings.galleryCopy) {
                AppSettings.changeGalleryCopy(it)
            }
            DownloadLimit()

            Header("Storage")
            StorageSection()

            Header("Data")
            Row(
                Modifier.fillMaxWidth().clickable {
                    history.clear()
                    Library.toast("Search history cleared")
                }.padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text("Clear search history (${history.items.size})", fontSize = 17.sp)
            }
        }
    }
}

/** Space used by the images inside the app, and the button that frees what the gallery already has. */
@Composable
private fun StorageSection() {
    LaunchedEffect(Unit) { Library.refresh() }
    val u = Library.usage
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text("In-app downloaded images", fontSize = 17.sp)
        Text("${formatBytes(u.appBytes)} · ${imageCount(u.appImages)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("${imageCount(u.galleryOnly)} kept only in the gallery", fontSize = 13.sp, color = Muted)
        if (u.missing > 0) {
            Text("${imageCount(u.missing)} no longer in the gallery (shown from online)", fontSize = 13.sp, color = Muted)
        }
        Button(
            onClick = { Library.cleanUp() },
            enabled = !Library.cleaning,
            modifier = Modifier.padding(top = 12.dp),
        ) { Text(if (Library.cleaning) "Cleaning…" else "Clean up leftover images") }
        Text(
            "Removes app copies of images that are already in your gallery, and unfinished downloads. They stay in Saved.",
            fontSize = 13.sp, color = Muted,
        )
    }
}

@Composable
private fun Header(text: String) {
    Text(text, Modifier.padding(start = 24.dp, top = 24.dp, bottom = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Muted)
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) OnAccent else TextColor,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) PinRed else PinGray)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

@Composable
private fun SwitchRow(title: String, desc: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            if (desc != null) Text(desc, fontSize = 13.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
