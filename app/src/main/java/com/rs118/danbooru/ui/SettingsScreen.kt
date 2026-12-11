package com.rs118.danbooru.ui

import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import com.rs118.danbooru.formatBytes
import com.rs118.danbooru.itemCount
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        TitleBar("Settings", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            SectionHeader("Recommendations")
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

            SectionHeader("Browsing")
            Text("Grid columns", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 17.sp)
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { n -> Choice("$n", AppSettings.columns == n) { AppSettings.changeColumns(n) } }
            }
            Text("Preview quality", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 17.sp)
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Low", "Medium", "High", "Highest").forEachIndexed { i, l -> Choice(l, AppSettings.previewQuality == i) { AppSettings.changePreviewQuality(i) } }
            }
            Text(
                "The size of the pictures in feeds. Lower uses less data and loads faster; Highest is sharpest but slow on mobile data.",
                Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 13.sp, color = Muted,
            )
            SwitchRow("Endless scrolling", "Off shows a Load more button at the end of the home feed", AppSettings.endless) {
                AppSettings.changeEndless(it)
            }

            SectionHeader("Show ratings")
            listOf("g" to "General", "s" to "Sensitive", "q" to "Questionable", "e" to "Explicit").forEach { (r, label) ->
                SwitchRow(label, null, AppSettings.allows(r)) { AppSettings.toggleRating(r) }
            }

            SectionHeader("Slideshow")
            Text("Time per image (videos play to the end)", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 17.sp)
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 8, 10, 15).forEach { s -> Choice("${s}s", AppSettings.slideSeconds == s) { AppSettings.changeSlideSeconds(s) } }
            }
            SwitchRow("Loop", "Start again from the beginning at the end", AppSettings.slideLoop) { AppSettings.changeSlideLoop(it) }

            SectionHeader("Downloads")
            SwitchRow("Copy to gallery", "Keep new downloads in Pictures/Danbooru (videos: Movies/Danbooru) instead of inside the app", AppSettings.galleryCopy) {
                AppSettings.changeGalleryCopy(it)
            }
            DownloadLimit()

            SectionHeader("Automation")
            SwitchRow(
                "Tasker plug-in",
                "Lets Tasker pull pictures from the app (action Plugin > Danbooru picture). Off = every Tasker request is refused. Pictures go to Pictures/DanbooruTasker.",
                AppSettings.tasker,
            ) { AppSettings.changeTasker(it) }
            if (AppSettings.tasker) {
                com.rs118.danbooru.tasker.OverlayPermissionRow()
                com.rs118.danbooru.tasker.BackgroundHelp()
            }

            SectionHeader("Storage")
            StorageSection()

            SectionHeader("Data")
            Row(
                Modifier.fillMaxWidth().clickable {
                    history.clear()
                    Interests.forgetSearches()
                    Library.toast("Search history cleared")
                }.padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Column {
                    Text("Clear search history (${history.items.size})", fontSize = 17.sp)
                    Text("Also forgets what For You learned from your searches", fontSize = 13.sp, color = Muted)
                }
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
        Text("Downloads kept in the app", fontSize = 17.sp)
        Text("${formatBytes(u.appBytes)} · ${itemCount(u.appImages)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("${itemCount(u.galleryOnly)} kept only in the gallery", fontSize = 13.sp, color = Muted)
        if (u.missing > 0) {
            Text("${itemCount(u.missing)} no longer in the gallery (shown from online)", fontSize = 13.sp, color = Muted)
        }
        Button(
            onClick = { Library.cleanUp() },
            enabled = !Library.cleaning,
            modifier = Modifier.padding(top = 12.dp),
        ) { Text(if (Library.cleaning) "Cleaning…" else "Clean up leftover files") }
        Text(
            "Removes app copies of files that are already in your gallery, and unfinished downloads. They stay in Saved.",
            fontSize = 13.sp, color = Muted,
        )
    }
}

@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) OnAccent else TextColor,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) PinRed else PinGray)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
    )
}
