package com.example.danbooru.ui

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.danbooru.AppSettings
import com.example.danbooru.Downloads
import com.example.danbooru.formatBytes
import com.example.danbooru.gridUrl
import com.example.danbooru.title

@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val running = Downloads.tasks.count { it.running }
    val queued = Downloads.tasks.size - running
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Downloading", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        DownloadLimit()
        if (Downloads.tasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text("Nothing is downloading.", textAlign = TextAlign.Center, color = Color.Gray)
            }
        } else {
            Text("$running active · $queued queued", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Color.Gray)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
                items(Downloads.tasks, key = { it.post.id }) { TaskRow(it) }
            }
        }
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
                Text("${formatBytes(t.done)} / $total", Modifier.weight(1f), fontSize = 13.sp, color = Color.Gray)
                Text(
                    if (t.running) "${formatBytes(t.speed)}/s" else "Queued",
                    fontSize = 13.sp, color = Color.Gray,
                )
            }
        }
    }
}

/** How many images may download at once. */
@Composable
fun DownloadLimit() {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
        Text("Simultaneous downloads", fontSize = 17.sp)
        Text("Extra images wait in a queue", fontSize = 13.sp, color = Color.Gray)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (1..6).forEach { n ->
                val on = AppSettings.maxDownloads == n
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (on) PinRed else PinGray)
                        .clickable { AppSettings.changeMaxDownloads(n); Downloads.pump() },
                    Alignment.Center,
                ) { Text("$n", color = if (on) Color.White else Color.Black, fontWeight = FontWeight.Bold) }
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
            .background(Color(0xFFF5F5F0)).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Download, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Downloading", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(if (count == 0) "Nothing in progress" else "$count in progress or queued", fontSize = 13.sp, color = Color.Gray)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}
