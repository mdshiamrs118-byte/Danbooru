package com.example.danbooru.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.Uri
import com.example.danbooru.Backup

/** "Back up" and "Restore" on the Account page. */
@Composable
fun BackupSection() {
    val ctx = LocalContext.current
    var picked by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) Backup.create(ctx, uri)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> picked = uri }
    val busy = Backup.busy

    Column(Modifier.padding(top = 12.dp)) {
        BackupRow(Icons.Outlined.Save, "Back up", busy ?: "Saved images, settings, tags and themes", busy == null) {
            val date = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date())
            save.launch("danbooru-backup-$date.zip")
        }
        BackupRow(Icons.Outlined.Restore, "Restore", "Load a backup file", busy == null) {
            // some file apps report zips under other types, so any file may be picked and is checked afterwards
            open.launch(arrayOf("*/*"))
        }
    }

    picked?.let { uri ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Restore this backup?") },
            text = { Text("Your current settings, tags and themes are replaced. Saved images are added to the ones here. The app restarts when done.") },
            confirmButton = { TextButton(onClick = { picked = null; Backup.restore(ctx, uri) }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BackupRow(icon: ImageVector, title: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).alpha(if (enabled) 1f else 0.5f).clickable(enabled = enabled, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null)
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(desc, fontSize = 13.sp, color = Muted)
        }
    }
}
