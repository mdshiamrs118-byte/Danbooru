package com.rs118.danbooru.tasker

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.widget.Toast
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
        Link("3. Ignore app hibernation", "Shows \"Let app always run in background?\"; tap Allow") { hibernation(ctx) }
        Link("4. App info", "Check Battery = No restrictions; lock the app in recents so swiping it away doesn't stop it") { appInfo(ctx) }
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

/** The battery optimization list, where Danbooru can be set to "Not optimized". */
private fun batteryExemption(ctx: Context) {
    if (!go(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) appInfo(ctx)
}

/** The "Let app always run in background?" popup, which keeps the phone from putting the app to sleep. */
private fun hibernation(ctx: Context) {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
        Toast.makeText(ctx, "Already allowed to always run in the background.", Toast.LENGTH_LONG).show()
        return
    }
    if (!go(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))) {
        go(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

private fun autostart(ctx: Context) {
    val screens = listOf(
        // Tecno / Infinix / itel (HiOS): Phone Master
        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
        "com.itel.autobootmanager" to "com.itel.autobootmanager.activity.AutoBootMgrActivity",
        "com.transsion.autobootmanager" to "com.transsion.autobootmanager.activity.AutoBootMgrActivity",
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
    // HiOS without a direct page: open Phone Master itself (App management > Autostart)
    val master = ctx.packageManager.getLaunchIntentForPackage("com.transsion.phonemaster")
    if (master != null && go(ctx, master)) {
        Toast.makeText(ctx, "In Phone Master open Autostart (or App management) and turn Danbooru on.", Toast.LENGTH_LONG).show()
        return
    }
    Toast.makeText(ctx, "This phone has no separate autostart list. Use option 1, 3 and 4.", Toast.LENGTH_LONG).show()
}
