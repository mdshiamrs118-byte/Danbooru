package com.rs118.danbooru.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Library
import com.rs118.danbooru.widget.Placed
import com.rs118.danbooru.widget.WidgetConfig
import com.rs118.danbooru.widget.WidgetEngine
import com.rs118.danbooru.widget.WidgetKind
import com.rs118.danbooru.widget.WidgetStore

/** Entry on the Account page. */
@Composable
fun WidgetsRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Widgets, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Widgets", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Add and edit the widgets on your home screen", fontSize = 13.sp, color = Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

private fun describe(c: WidgetConfig): String {
    val source = when (c.source) {
        "all" -> "Home"
        "foryou" -> "For You"
        "saved" -> "Saved"
        "favorites" -> "Favorites"
        else -> "Tags: ${c.tags}"
    }
    val every = when {
        c.refreshSec <= 0 -> "manual"
        c.refreshSec % 86400 == 0L -> "every ${c.refreshSec / 86400} day"
        c.refreshSec % 3600 == 0L -> "every ${c.refreshSec / 3600} h"
        c.refreshSec % 60 == 0L -> "every ${c.refreshSec / 60} min"
        else -> "every ${c.refreshSec} s"
    }
    return "$source · ${c.cols}×${c.rows} · ${if (c.random) "random" else "in order"} · $every"
}

/** The widgets that are on the home screen, to edit, plus buttons to add new ones. */
@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Placed?>(null) }
    val placed = remember(version) { WidgetStore.placed(ctx) }
    BackHandler(editing != null) { editing = null }

    val e = editing
    if (e != null) {
        WidgetEditor(
            title = e.kind.label,
            initial = e.config,
            onSave = { cfg ->
                WidgetStore.put(ctx, e.id, cfg)
                WidgetEngine.enqueue(ctx, e.id, 0)
                editing = null
                version++
            },
            onBack = { editing = null },
        )
        return
    }

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Widgets", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SectionHeader("On your home screen")
            if (placed.isEmpty()) {
                Text(
                    "None yet. Add one below, or from the home screen: hold an empty spot, choose Widgets, then Danbooru.",
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Muted, fontSize = 14.sp,
                )
            }
            placed.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { editing = p }.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.kind.label, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(describe(p.config), fontSize = 13.sp, color = Muted)
                    }
                    TextButton(onClick = { WidgetEngine.enqueue(ctx, p.id, 2); Library.toast("Refreshing") }) { Text("Refresh") }
                }
            }

            SectionHeader("Add a widget")
            WidgetKind.entries.forEach { k ->
                Row(
                    Modifier.fillMaxWidth().clickable { pin(ctx, k) }.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(k.label, fontSize = 17.sp)
                        Text(k.about, fontSize = 13.sp, color = Muted)
                    }
                    Text("Add", color = PinRed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun pin(ctx: android.content.Context, kind: WidgetKind) {
    val mgr = AppWidgetManager.getInstance(ctx)
    if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(ctx, kind.provider), null, null)
    else Library.toast("Your launcher can't add it from here. Hold an empty spot on the home screen, choose Widgets, then Danbooru.")
}
