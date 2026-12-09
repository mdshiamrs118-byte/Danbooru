package com.rs118.danbooru.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Backup
import com.rs118.danbooru.BackupPart
import com.rs118.danbooru.GalleryPermission

/** Entry on the Account page. */
@Composable
fun BackupRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.SettingsBackupRestore, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Backup and Restore", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(Backup.busy ?: "Keep a copy of your data, or load one", fontSize = 13.sp, color = Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(BackupPart.defaults) }
    var expanded by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            val parts = chosen
            // reading gallery files needs storage access on Android 8 and 9
            GalleryPermission.then(ctx, BackupPart.GALLERY in parts) { Backup.create(ctx, uri, parts) }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> picked = uri }
    val busy = Backup.busy
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, label = "arrow")

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Backup and Restore", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            // the Backup button, with the arrow along its bottom that opens the choices
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PinGray)) {
                val ready = busy == null && chosen.isNotEmpty()
                BigButton(
                    Icons.Outlined.Save, "Backup",
                    when {
                        busy != null -> busy
                        chosen.isEmpty() -> "Choose at least one thing below"
                        chosen.size == BackupPart.values().size -> "Everything"
                        chosen == BackupPart.defaults -> "Everything except gallery files and account"
                        else -> BackupPart.values().filter { it in chosen }.joinToString { it.label }
                    },
                    ready,
                ) {
                    val date = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date())
                    save.launch("danbooru-backup-$date.zip")
                }
                Box(
                    Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 6.dp),
                    Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown, if (expanded) "Hide choices" else "Choose what to back up",
                        Modifier.rotate(arrow), tint = Muted,
                    )
                }
                AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        BackupPart.values().forEach { part ->
                            val on = part in chosen
                            Row(
                                Modifier.fillMaxWidth().toggleable(value = on, enabled = busy == null, role = Role.Checkbox) {
                                    var next = if (it) chosen + part else chosen - part
                                    // gallery files go together with the saved list
                                    if (it && part == BackupPart.GALLERY) next = next + BackupPart.SAVED
                                    if (!it && part == BackupPart.SAVED) next = next - BackupPart.GALLERY
                                    chosen = next
                                }.padding(
                                    start = if (part == BackupPart.GALLERY) 32.dp else 16.dp,
                                    end = 16.dp, top = 8.dp, bottom = 8.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(part.label, fontSize = 16.sp)
                                    Text(part.detail, fontSize = 12.sp, color = Muted)
                                }
                                Checkbox(checked = on, onCheckedChange = null, enabled = busy == null)
                            }
                        }
                    }
                }
            }

            Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PinGray)) {
                BigButton(Icons.Outlined.Restore, "Restore", "Load a backup file", busy == null) {
                    // some file apps report zips under other types, so any file may be picked and is checked afterwards
                    open.launch(arrayOf("*/*"))
                }
            }
            Text(
                "Your login is only included if you tick Account.",
                Modifier.padding(horizontal = 8.dp, vertical = 12.dp), fontSize = 13.sp, color = Muted,
            )
        }
    }

    picked?.let { uri ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "What the file contains replaces what you have now. Saved images are added to the ones here. " +
                        "Anything not in the file stays as it is. The app restarts when done."
                )
            },
            confirmButton = { TextButton(onClick = { picked = null; Backup.restore(ctx, uri) }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BigButton(icon: ImageVector, title: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f).clickable(enabled = enabled, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null)
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(desc, fontSize = 13.sp, color = Muted)
        }
    }
}
