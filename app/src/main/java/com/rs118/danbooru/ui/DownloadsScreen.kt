package com.rs118.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Downloads
import com.rs118.danbooru.formatBytes
import com.rs118.danbooru.gridUrl
import com.rs118.danbooru.title

@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val running = Downloads.tasks.count { it.running }
    val queued = Downloads.tasks.size - running
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Downloading", onBack)
        DownloadLimit()
        if (Downloads.tasks.isEmpty() && Downloads.failed.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text("Nothing is downloading.", textAlign = TextAlign.Center, color = Muted)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
                if (Downloads.tasks.isNotEmpty()) {
                    item(key = "head") {
                        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("$running active · $queued queued", Modifier.weight(1f), color = Muted)
                            TextButton(onClick = { Downloads.cancelAll() }) { Text("Cancel all") }
                        }
                    }
                    items(Downloads.tasks.toList(), key = { it.post.id }) { TaskRow(it) }
                }
                if (Downloads.failed.isNotEmpty()) {
                    item(key = "failedHead") {
                        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Failed (${Downloads.failed.size})", Modifier.weight(1f), color = Muted)
                            TextButton(onClick = { Downloads.retryAll() }) { Text("Retry all") }
                        }
                    }
                    items(Downloads.failed.toList(), key = { "f" + it.post.id }) { FailedRow(it) }
                }
            }
        }
    }
}

@Composable
private fun FailedRow(f: Downloads.Failed) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = f.post.gridUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(PinGray),
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(f.post.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Download failed", fontSize = 13.sp, color = Muted)
        }
        TextButton(onClick = { Downloads.retry(f) }) { Text("Retry") }
        IconButton(onClick = { Downloads.dismiss(f) }) { Icon(Icons.Filled.Close, "Dismiss") }
    }
}

@Composable
private fun TaskRow(t: Downloads.Task) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = t.post.gridUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(68.dp).clip(RoundedCornerShape(14.dp)).background(PinGray),
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(t.post.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val bar = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            val fraction = t.fraction
            when {
                !t.running -> LinearProgressIndicator(progress = { 0f }, modifier = bar, color = PinRed, trackColor = PinGray)
                fraction < 0f -> LinearProgressIndicator(modifier = bar, color = PinRed, trackColor = PinGray)
                else -> LinearProgressIndicator(progress = { fraction }, modifier = bar, color = PinRed, trackColor = PinGray)
            }
            val total = if (t.total > 0) formatBytes(t.total) else "?"
            Row {
                Text("${formatBytes(t.done)} / $total", Modifier.weight(1f), fontSize = 13.sp, color = Muted)
                Text(
                    if (t.running) "${formatBytes(t.speed)}/s" else "Queued",
                    fontSize = 13.sp, color = Muted,
                )
            }
        }
        IconButton(onClick = { Downloads.cancel(t) }) { Icon(Icons.Filled.Close, "Cancel download") }
    }
}

/** How many images may download at once. */
@Composable
fun DownloadLimit() {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
        Text("Simultaneous downloads", fontSize = 17.sp)
        Text("Extra downloads wait in a queue", fontSize = 13.sp, color = Muted)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (1..6).forEach { n ->
                val on = AppSettings.maxDownloads == n
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (on) PinRed else PinGray)
                        .clickable { AppSettings.changeMaxDownloads(n); Downloads.pump() },
                    Alignment.Center,
                ) { Text("$n", color = if (on) OnAccent else TextColor, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Entry on the Account page. */
@Composable
fun DownloadingRow(onClick: () -> Unit) {
    val count = Downloads.tasks.size
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Download, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Downloading", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(if (count == 0) "Nothing in progress" else "$count in progress or queued", fontSize = 13.sp, color = Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}
