package com.rs118.danbooru.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Actions

/** Version, credits and links. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val info = remember {
        runCatching {
            val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
            (p.versionName ?: "?") to code
        }.getOrDefault("?" to 0L)
    }
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("About", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PinGray).padding(20.dp)) {
                Text("Danbooru", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("A Danbooru client for Android", color = Muted, modifier = Modifier.padding(top = 2.dp))
                Text("Version ${info.first} (build ${info.second})", Modifier.padding(top = 12.dp), fontSize = 14.sp)
                Text("Developed by Rs118", Modifier.padding(top = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
            Section("What it does") {
                Line("For You feed that learns from what you favorite, save and search")
                Line("Saved posts that work offline, collections, and artists you follow")
                Line("Hold menu, multi-select, slideshow, sort and filter")
                Line("Tasker plug-in, backup and restore, daily top post")
            }
            Section("Links") {
                Link("Danbooru website", "https://danbooru.donmai.us") { Actions.openUrl(ctx, it) }
                Link("App source and builds", "https://github.com/mdshiamrs118-byte/Danbooru") { Actions.openUrl(ctx, it) }
            }
            Section("Credits") {
                Line("Pictures and data come from Danbooru. All images belong to their artists.")
                Line("This app is not made by or affiliated with Danbooru.")
                Line("Cloud upload runs rclone (MIT license) and follows the approach of Round Sync (GPL-3.0).")
                Line("Built with Kotlin, Jetpack Compose, Coil, OkHttp, Media3 and WorkManager.")
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Muted)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PinGray).padding(vertical = 6.dp)) { content() }
}

@Composable
private fun Line(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 15.sp)
}

@Composable
private fun Link(label: String, url: String, open: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { open(url) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 16.sp)
            Text(url, fontSize = 12.sp, color = Muted)
        }
    }
}
