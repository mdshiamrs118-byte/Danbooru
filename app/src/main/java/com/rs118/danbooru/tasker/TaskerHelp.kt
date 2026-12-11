package com.rs118.danbooru.tasker

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Phones often stop apps that are closed, so Tasker's requests never reach them. These open the settings that allow it. */
@Composable
fun BackgroundHelp() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(
            "Tasker does nothing when the app is closed? Many phones (Xiaomi, Oppo, Vivo, Huawei, Samsung ...) stop closed apps and block them from receiving Tasker's request. Allow these:",
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp,
        )
        Link("1. No battery restrictions", "Lets Danbooru run when Tasker asks") { batteryExemption(ctx) }
        Link("2. Autostart", "Xiaomi / Oppo / Vivo / Huawei: turn Danbooru on in the autostart list") { autostart(ctx) }
        Link("3. App info", "Check Battery = No restrictions; lock the app in recents so swiping it away doesn't stop it") { appInfo(ctx) }
    }
}

@Composable
private fun Link(title: String, desc: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(title, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
        Text(desc, fontSize = 13.sp)
    }
}

private fun go(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

private fun appInfo(ctx: Context) {
    go(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
}

private fun batteryExemption(ctx: Context) {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) { appInfo(ctx); return }
    if (!go(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))) {
        go(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

private fun autostart(ctx: Context) {
    val screens = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity",
    )
    for ((pkg, cls) in screens) {
        if (go(ctx, Intent().setComponent(ComponentName(pkg, cls)))) return
    }
    appInfo(ctx)    // other phones: no separate list, the app info page has the switches
}
