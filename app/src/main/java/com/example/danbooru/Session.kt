package com.example.danbooru

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** Logged-in Danbooru account: website session cookie + a cached copy of the profile. */
object Session {
    private lateinit var prefs: SharedPreferences

    var cookie by mutableStateOf("")
        private set
    var profile by mutableStateOf<JsonObject?>(null)
        private set

    val loggedIn: Boolean get() = cookie.isNotBlank() && profile != null
    val name: String? get() = profile?.str("name")?.replace('_', ' ')
    val userId: Long get() = profile?.str("id")?.toLongOrNull() ?: 0L
    val level: String
        get() = profile?.str("level_string") ?: when (profile?.str("level")?.toIntOrNull()) {
            20 -> "Gold"; 30 -> "Platinum"; 31 -> "Builder"; 32 -> "Contributor"
            35 -> "Approver"; 37 -> "Moderator"; 40 -> "Admin"; 50 -> "Owner"; else -> "Member"
        }

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        cookie = prefs.getString("cookie", "").orEmpty()
        profile = prefs.getString("profile", null)?.let {
            runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull()
        }
    }

    fun login(cookie: String, profile: JsonObject) {
        this.cookie = cookie
        this.profile = profile
        prefs.edit().putString("cookie", cookie).putString("profile", profile.toString()).apply()
    }

    fun updateProfile(profile: JsonObject) {
        this.profile = profile
        prefs.edit().putString("profile", profile.toString()).apply()
    }

    /** Keeps the session cookie fresh when the site sends new Set-Cookie headers. */
    fun mergeCookies(setCookies: List<String>) {
        if (cookie.isBlank()) return
        val map = LinkedHashMap<String, String>()
        cookie.split(';').map { it.trim() }.filter { '=' in it }.forEach {
            map[it.substringBefore('=')] = it.substringAfter('=')
        }
        for (sc in setCookies) {
            val pair = sc.substringBefore(';')
            if ('=' in pair) map[pair.substringBefore('=').trim()] = pair.substringAfter('=').trim()
        }
        val merged = map.entries.joinToString("; ") { "${it.key}=${it.value}" }
        if (merged != cookie) {
            cookie = merged
            prefs.edit().putString("cookie", merged).apply()
        }
    }

    fun logout() {
        cookie = ""
        profile = null
        prefs.edit().remove("cookie").remove("profile").apply()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }
}
