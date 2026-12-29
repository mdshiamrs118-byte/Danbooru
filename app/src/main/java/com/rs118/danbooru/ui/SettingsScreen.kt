package com.rs118.danbooru.ui

import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import com.rs118.danbooru.formatBytes
import com.rs118.danbooru.itemCount
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.rs118.danbooru.Downloads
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
import kotlinx.coroutines.launch
import com.rs118.danbooru.Updater
import androidx.compose.material3.TextButton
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
import com.rs118.danbooru.Cloud

@Composable
fun SettingsScreen(history: HistoryStore, onBack: () -> Unit, onRecommendations: () -> Unit, onAbout: () -> Unit, onCloud: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) Library.toast("Notifications are blocked, so the daily post can't show. Allow them in Android settings.")
    }
    var helpOpen by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var radialOpen by remember { mutableStateOf(false) }
    var folderEdit by remember { mutableStateOf<Boolean?>(null) }
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Settings", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
            Group("For You") {
                NavRow("Recommendation tags (${Interests.visible().size})", "See, add, remove and set intensity for the tags behind For You", onClick = onRecommendations)
            }

            Group("Browsing") {
                Option("Grid columns") {
                    (1..4).forEach { n -> Pill("$n", AppSettings.columns == n) { AppSettings.changeColumns(n) } }
                }
                Divider()
                Option("Preview quality", "Lower uses less data and loads faster. Highest is sharpest but slow on mobile data.") {
                    listOf("Low", "Medium", "High", "Highest").forEachIndexed { i, l -> Pill(l, AppSettings.previewQuality == i) { AppSettings.changePreviewQuality(i) } }
                }
                Divider()
                Toggle("Colour backdrop", "The post page background takes its colour from the picture", AppSettings.colorBackdrop) { AppSettings.changeColorBackdrop(it) }
                Divider()
                Toggle("Endless scrolling", "Off shows a Load more button at the end of the home feed", AppSettings.endless) { AppSettings.changeEndless(it) }
            }

            Group("Show ratings") {
                val all = listOf("g" to "General", "s" to "Sensitive", "q" to "Questionable", "e" to "Explicit")
                all.forEachIndexed { i, (r, label) ->
                    if (i > 0) Divider()
                    Toggle(label, null, AppSettings.allows(r)) { AppSettings.toggleRating(r) }
                }
            }

            Group("Hold menu") {
                NavRow("Icons of the hold menu", "Choose which icons appear when you hold an image, and their order") { radialOpen = true }
            }
            if (radialOpen) RadialSettingsDialog { radialOpen = false }
            folderEdit?.let { video -> FolderDialog(video) { folderEdit = null } }

            Group("Slideshow") {
                Option("Time per image", "Videos play to the end") {
                    listOf(3, 5, 8, 10, 15).forEach { sec -> Pill("${sec}s", AppSettings.slideSeconds == sec) { AppSettings.changeSlideSeconds(sec) } }
                }
                Divider()
                Toggle("Loop", "Start again from the beginning at the end", AppSettings.slideLoop) { AppSettings.changeSlideLoop(it) }
            }

            Group("Downloads") {
                Toggle(
                    "Copy to gallery", "Keep new downloads in Pictures/Danbooru (videos: Movies/Danbooru) instead of inside the app",
                    AppSettings.galleryCopy,
                ) { AppSettings.changeGalleryCopy(it) }
                Divider()
                NavRow("Picture folder", AppSettings.pictureFolder) { folderEdit = false }
                Divider()
                NavRow("Video folder", AppSettings.videoFolder) { folderEdit = true }
                Divider()
                Option("Simultaneous downloads", "Extra downloads wait in a queue") {
                    (1..6).forEach { n -> Pill("$n", AppSettings.maxDownloads == n) { AppSettings.changeMaxDownloads(n); Downloads.pump() } }
                }
            }

            Group("Cloud storage") {
                NavRow(
                    "Cloud storage",
                    if (Cloud.ready) "Uploading to ${Cloud.remote}" else "Optional: download a small add-on to send saves to Google Drive, Dropbox and more",
                    onClick = onCloud,
                )
            }

            Group("Daily top post") {
                Toggle(
                    "Daily notification", "Every day, a notification with the best post. Tap it to open the post.",
                    AppSettings.dailyPost,
                ) { on ->
                    AppSettings.changeDailyPost(on)
                    com.rs118.danbooru.DailyPost.reschedule(ctx)
                    if (on && android.os.Build.VERSION.SDK_INT >= 33) askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                if (AppSettings.dailyPost) {
                    Divider()
                    val m = AppSettings.dailyMinutes
                    NavRow("Time", "%d:%02d".format(m / 60, m % 60)) {
                        android.app.TimePickerDialog(ctx, { _, h, min ->
                            AppSettings.changeDailyMinutes(h * 60 + min)
                            com.rs118.danbooru.DailyPost.reschedule(ctx)
                        }, m / 60, m % 60, true).show()
                    }
                    Divider()
                    Option("Pick from") {
                        Pill("Top of Danbooru", AppSettings.dailyMode == 0) { AppSettings.changeDailyMode(0) }
                        Pill("My interests", AppSettings.dailyMode == 1) { AppSettings.changeDailyMode(1) }
                    }
                    Divider()
                    NavRow("Send one now", "To see how it looks", arrow = false) {
                        com.rs118.danbooru.DailyPost.sendNow(ctx)
                        Library.toast("It should arrive in a few seconds")
                    }
                }
            }

            Group("Automation") {
                Toggle(
                    "Tasker plug-in", "Lets Tasker pull pictures and open posts. Off = every Tasker request is refused.",
                    AppSettings.tasker,
                ) { AppSettings.changeTasker(it) }
                if (AppSettings.tasker) {
                    Divider()
                    NavRow(
                        "If Tasker does nothing when the app is closed", if (helpOpen) "Tap to hide" else "Battery, autostart and overlay permissions",
                    ) { helpOpen = !helpOpen }
                    if (helpOpen) {
                        com.rs118.danbooru.tasker.OverlayPermissionRow()
                        com.rs118.danbooru.tasker.BackgroundHelp()
                    }
                }
            }

            Group("Storage") { StorageSection() }

            Group("Updates") {
                Toggle("Check for updates", "Looks at the Releases page once a day when the app opens", Updater.auto) { Updater.changeAuto(it) }
                Divider()
                NavRow(
                    if (Updater.checking) "Checking…" else "Check now",
                    Updater.status.ifBlank { "You have version ${Updater.installed}" }, arrow = false,
                ) { scope.launch { Updater.check() } }
            }

            Group("About") {
                NavRow("About Danbooru", "Version, credits and links", onClick = onAbout)
            }

            Group("Data") {
                NavRow(
                    "Clear search history (${history.items.size})", "Also forgets what For You learned from your searches", arrow = false,
                ) {
                    history.clear()
                    Interests.forgetSearches()
                    Library.toast("Search history cleared")
                }
            }
        }
    }
}

/** A titled card holding related settings. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp)) {
        Text(title, Modifier.padding(start = 8.dp, bottom = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Muted)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PinGray), content = content)
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Muted.copy(alpha = 0.2f))
}

/** A setting with a switch; the whole line can be tapped. */
@Composable
private fun Toggle(title: String, desc: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 16.sp)
            if (desc != null) Text(desc, fontSize = 13.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** A line that opens something (with an arrow), or runs an action (without). */
@Composable
private fun NavRow(title: String, desc: String?, arrow: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 16.sp)
            if (desc != null) Text(desc, fontSize = 13.sp, color = Muted)
        }
        if (arrow) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

/** A setting with a few choices under its name. */
@Composable
private fun Option(title: String, desc: String? = null, choices: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, fontSize = 16.sp)
        if (desc != null) Text(desc, fontSize = 13.sp, color = Muted)
        Row(
            Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { choices() }
    }
}

/** One choice; stands out from the card it sits on. */
@Composable
private fun Pill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) OnAccent else TextColor,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) PinRed else TextColor.copy(alpha = 0.1f))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

/** Space used by the images inside the app, and the button that frees what the gallery already has. */
@Composable
private fun StorageSection() {
    LaunchedEffect(Unit) { Library.refresh() }
    val u = Library.usage
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Downloads kept in the app", fontSize = 16.sp)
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

/** Edits where pictures (or videos) are saved on the phone. */
@Composable
private fun FolderDialog(video: Boolean, onClose: () -> Unit) {
    var text by remember { mutableStateOf(if (video) AppSettings.videoFolder else AppSettings.pictureFolder) }
    val ok = AppSettings.folderOk(video, text)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (video) "Video folder" else "Picture folder") },
        text = {
            Column {
                Text(
                    if (video) "Inside the phone storage. Must start with Movies, DCIM or Pictures." else "Inside the phone storage. Must start with Pictures or DCIM.",
                    fontSize = 13.sp, color = Muted,
                )
                androidx.compose.material3.OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
                    isError = !ok, label = { Text("Folder") },
                )
                if (!ok) Text("Android doesn't allow that start.", color = PinRed, fontSize = 12.sp)
                Text("Images already saved stay where they are.", Modifier.padding(top = 6.dp), fontSize = 12.sp, color = Muted)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (video) AppSettings.changeVideoFolder(text) else AppSettings.changePictureFolder(text); onClose() }, enabled = ok) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = { text = if (video) "Movies/Danbooru" else "Pictures/Danbooru" }) { Text("Default") }
        },
    )
}
