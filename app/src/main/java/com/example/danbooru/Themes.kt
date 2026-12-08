package com.example.danbooru

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow

/** Colors are 0xAARRGGBB. [radius] and [gap] are in dp. */
@Serializable
data class AppTheme(
    val id: String,
    val name: String,
    val background: Long,
    val surface: Long,       // cards, chips, placeholders
    val accent: Long,
    val text: Long,
    val muted: Long,         // secondary text
    val radius: Int = 16,    // image corners
    val gap: Int = 6,        // space between images
    val titles: Boolean = true,
)

/** How bright a color looks, 0..1 (WCAG). */
fun luminance(c: Long): Double {
    fun part(shift: Int): Double {
        val v = ((c shr shift) and 0xFF) / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
}

/** 1 (same) to 21 (black on white). */
fun contrast(a: Long, b: Long): Double {
    val x = luminance(a)
    val y = luminance(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}

fun isDarkColor(c: Long) = luminance(c) < 0.2

/** White or near-black, whichever reads better on [c]. */
fun readableOn(c: Long): Long = if (contrast(c, 0xFFFFFFFF) >= 3.0) 0xFFFFFFFF else 0xFF111111

private fun preset(id: String, name: String, bg: Long, surface: Long, accent: Long, text: Long, muted: Long) =
    AppTheme(id, name, bg, surface, accent, text, muted)

object Themes {
    val presets = listOf(
        preset("light", "Light", 0xFFFFFFFF, 0xFFEFEFEF, 0xFFE60023, 0xFF111111, 0xFF767676),
        preset("dark", "Dark", 0xFF121212, 0xFF242424, 0xFFFF4D63, 0xFFF1F1F1, 0xFFA0A0A0),
        preset("amoled", "AMOLED", 0xFF000000, 0xFF141414, 0xFFFF3B55, 0xFFFFFFFF, 0xFF9A9A9A),
        preset("sakura", "Sakura", 0xFFFFF5F8, 0xFFFCE3EC, 0xFFD6336C, 0xFF3A1F2B, 0xFF8C6474),
        preset("lavender", "Lavender", 0xFFF8F6FF, 0xFFEAE5FB, 0xFF6C4FD6, 0xFF241C40, 0xFF6F6890),
        preset("sky", "Sky", 0xFFF3F9FF, 0xFFE0EFFC, 0xFF0B72C9, 0xFF10243A, 0xFF5B7288),
        preset("mint", "Mint", 0xFFF2FBF7, 0xFFDCF3E9, 0xFF0F8A64, 0xFF11312A, 0xFF557A6E),
        preset("matcha", "Matcha", 0xFFF6F7EC, 0xFFE7EBD2, 0xFF5E7D1E, 0xFF2A3016, 0xFF6F7650),
        preset("coffee", "Coffee", 0xFF1E1713, 0xFF33271F, 0xFFD49A6A, 0xFFF3E7DC, 0xFFB09C8C),
        preset("mocha", "Mocha", 0xFF1E1E2E, 0xFF313244, 0xFFCBA6F7, 0xFFCDD6F4, 0xFFA6ADC8),
        preset("ocean", "Ocean", 0xFF0B1B2B, 0xFF142D45, 0xFF38BDF8, 0xFFE3F2FD, 0xFF8FAFC6),
        preset("forest", "Forest", 0xFF0F1A14, 0xFF1C2E23, 0xFF4ADE80, 0xFFE6F4EA, 0xFF93B09D),
        preset("midnight", "Midnight Purple", 0xFF130F24, 0xFF231C3F, 0xFFA78BFA, 0xFFEDE9FE, 0xFFA39BC4),
        preset("sunset", "Sunset", 0xFF241220, 0xFF3A1D30, 0xFFFF8A4C, 0xFFFFEDE3, 0xFFC99FA8),
        preset("crimson", "Crimson Night", 0xFF15090B, 0xFF2A1216, 0xFFF43F5E, 0xFFFCE7EA, 0xFFBB8E95),
        preset("cyberpunk", "Cyberpunk", 0xFF0D0221, 0xFF1D0B3D, 0xFFFF2BD6, 0xFFE0FBFF, 0xFF6FD6E8),
        preset("nord", "Nord", 0xFF2E3440, 0xFF3B4252, 0xFF88C0D0, 0xFFECEFF4, 0xFFAEB7C8),
        preset("dracula", "Dracula", 0xFF282A36, 0xFF44475A, 0xFFFF79C6, 0xFFF8F8F2, 0xFFB4B7D0),
        preset("solar_light", "Solarized Light", 0xFFFDF6E3, 0xFFEEE8D5, 0xFFB58900, 0xFF073642, 0xFF586E75),
        preset("solar_dark", "Solarized Dark", 0xFF002B36, 0xFF073642, 0xFF2AA198, 0xFFEEE8D5, 0xFF93A1A1),
    )

    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    val custom = mutableStateListOf<AppTheme>()
    var currentId by mutableStateOf("light")
        private set

    val current: AppTheme get() = find(currentId) ?: presets.first()
    private fun find(id: String) = presets.firstOrNull { it.id == id } ?: custom.firstOrNull { it.id == id }

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        prefs.getString("themes_custom", null)?.let { s ->
            runCatching { custom.addAll(json.decodeFromString<List<AppTheme>>(s)) }
        }
        currentId = prefs.getString("theme", "light") ?: "light"
    }

    private fun persist() {
        prefs.edit().putString("theme", currentId).putString("themes_custom", json.encodeToString(custom.toList())).apply()
    }

    fun select(id: String) {
        if (find(id) == null) return
        currentId = id
        persist()
    }

    /** A new id for a custom theme. */
    fun newId(): String {
        var n = 1
        while (custom.any { it.id == "custom$n" }) n++
        return "custom$n"
    }

    /** Adds or replaces a custom theme and switches to it. */
    fun save(t: AppTheme) {
        val i = custom.indexOfFirst { it.id == t.id }
        if (i >= 0) custom[i] = t else custom.add(t)
        currentId = t.id
        persist()
    }

    fun delete(id: String) {
        custom.removeAll { it.id == id }
        if (currentId == id) currentId = "light"
        persist()
    }
}
