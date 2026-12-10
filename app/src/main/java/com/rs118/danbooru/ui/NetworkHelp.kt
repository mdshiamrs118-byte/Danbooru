package com.rs118.danbooru.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Errors that mean the network is blocking or redirecting Danbooru (a filter, a portal, a bad DNS). */
private fun looksBlocked(msg: String): Boolean {
    val m = msg.lowercase()
    return listOf("not verified", "certificate", "unable to resolve", "unknownhost", "sslhandshake", "trust anchor", "ssl").any { it in m }
}

/** An error message. When it looks like the network is blocking Danbooru, it also says what to do about it. */
@Composable
fun ErrorText(msg: String) {
    val ctx = LocalContext.current
    Text(msg, color = Muted)
    if (!looksBlocked(msg)) return
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(PinGray).padding(16.dp)) {
        Text("This network seems to be blocking Danbooru", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Your Wi-Fi, mobile network or a filter is answering instead of Danbooru. Two ways around it:",
            Modifier.padding(top = 6.dp), fontSize = 14.sp,
        )
        Text("1. Change Private DNS", Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium, fontSize = 14.sp)
        Text(
            "Settings → Network & internet → Private DNS (on some phones: Connection & sharing). " +
                "Choose \"Private DNS provider hostname\" and enter:\none.one.one.one\nthen Save and press Retry.",
            fontSize = 14.sp,
        )
        Text("2. Or use a VPN", Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium, fontSize = 14.sp)
        Text("Turn on any VPN app, then press Retry.", fontSize = 14.sp)
        TextButton(onClick = {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) { Text("Open network settings") }
    }
}
