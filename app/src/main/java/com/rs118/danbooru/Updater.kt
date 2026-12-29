package com.rs118.danbooru

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Looks at the Releases page of the project for a newer version of the app. */
object Updater {
    private const val REPO = "mdshiamrs118-byte/Danbooru"
    private const val DAY = 24L * 60 * 60 * 1000

    class Release(val version: String, val notes: String, val apkUrl: String?, val pageUrl: String)

    private lateinit var prefs: android.content.SharedPreferences
    private var current = "0"

    /** A newer version, once found. */
    var available by mutableStateOf<Release?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    /** The result of the last check: "Up to date", "Couldn't check: ...", or empty. */
    var status by mutableStateOf("")
        private set
    /** Set when a check found something the person hasn't been told about yet. */
    var showDialog by mutableStateOf(false)

    var auto by mutableStateOf(true)
        private set

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        auto = prefs.getBoolean("update_auto", true)
        current = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "0"
    }

    fun changeAuto(v: Boolean) { auto = v; prefs.edit().putBoolean("update_auto", v).apply() }

    val installed: String get() = current

    /** Checks once a day when the app opens (if switched on). */
    suspend fun checkIfDue() {
        if (!auto) return
        val last = prefs.getLong("update_last", 0L)
        if (System.currentTimeMillis() - last < DAY) return
        check(silent = true)
    }

    /** [silent]: only speak up when there is something new. */
    suspend fun check(silent: Boolean = false) {
        if (checking) return
        checking = true
        if (!silent) status = ""
        try {
            val body = DanbooruApi.fetchText("https://api.github.com/repos/$REPO/releases?per_page=30")
            val newest = withContext(Dispatchers.Default) { pickNewest(body) }
            prefs.edit().putLong("update_last", System.currentTimeMillis()).apply()
            if (newest != null && isNewer(newest.version, current)) {
                available = newest
                status = "Version ${newest.version} is available"
                // only pop up once per version
                if (prefs.getString("update_told", "") != newest.version) {
                    prefs.edit().putString("update_told", newest.version).apply()
                    showDialog = true
                } else if (!silent) showDialog = true
            } else {
                available = null
                if (!silent) status = "You have the latest version ($current)"
            }
        } catch (e: Exception) {
            if (!silent) status = "Couldn't check: ${e.message}"
        } finally {
            checking = false
        }
    }

    private fun pickNewest(body: String): Release? {
        val arr = Json.parseToJsonElement(body) as? JsonArray ?: return null
        var best: Release? = null
        for (el in arr) {
            val o = el as? JsonObject ?: continue
            val tag = (o["tag_name"] as? JsonPrimitive)?.content ?: continue
            if (!Regex("v\\d+(\\.\\d+)*").matches(tag)) continue          // skips the engine release
            if ((o["draft"] as? JsonPrimitive)?.content == "true") continue
            val v = tag.removePrefix("v")
            if (best != null && !isNewer(v, best.version)) continue
            val assets = o["assets"] as? JsonArray
            val apk = assets?.mapNotNull { it as? JsonObject }?.firstOrNull {
                val n = (it["name"] as? JsonPrimitive)?.content.orEmpty()
                n.endsWith(".apk") && !n.contains("debug")
            }?.get("browser_download_url")?.let { (it as? JsonPrimitive)?.content }
            best = Release(
                v, (o["body"] as? JsonPrimitive)?.content.orEmpty(), apk,
                (o["html_url"] as? JsonPrimitive)?.content ?: "https://github.com/$REPO/releases",
            )
        }
        return best
    }

    /** "4.10" is newer than "4.9". */
    fun isNewer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
