package com.example.danbooru.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.danbooru.AppTheme
import com.example.danbooru.Themes
import com.example.danbooru.contrast
import com.example.danbooru.readableOn
import kotlin.math.roundToInt

@Composable
fun ThemeScreen(onBack: () -> Unit) {
    var editing by remember { mutableStateOf<AppTheme?>(null) }
    val draft = editing
    if (draft != null) {
        BackHandler { editing = null }
        ThemeEditor(draft, onClose = { editing = null })
        return
    }
    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleRow("Theme", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            Button(
                onClick = {
                    // a new theme starts as a copy of the one in use
                    editing = Themes.current.copy(id = Themes.newId(), name = "My theme ${Themes.custom.size + 1}")
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Create custom theme", fontWeight = FontWeight.Bold) }
            if (Themes.custom.isNotEmpty()) {
                Section("Your themes")
                ThemeGrid(Themes.custom.toList()) { editing = it }
            }
            Section("Presets")
            ThemeGrid(Themes.presets, onEdit = null)
        }
    }
}

@Composable
private fun TitleRow(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Section(text: String) {
    Text(text, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Muted)
}

@Composable
private fun ThemeGrid(themes: List<AppTheme>, onEdit: ((AppTheme) -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        themes.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { t -> ThemeCard(t, onEdit, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** A small picture of the theme in its own colors. */
@Composable
private fun ThemeCard(t: AppTheme, onEdit: ((AppTheme) -> Unit)?, modifier: Modifier) {
    val on = Themes.currentId == t.id
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(Color(t.background))
            .border(if (on) 3.dp else 1.dp, if (on) PinRed else Muted.copy(alpha = 0.35f), shape)
            .clickable { Themes.select(t.id) }.padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 34.dp, height = 44.dp).clip(RoundedCornerShape(8.dp)).background(Color(t.surface)))
            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                Text("Aa", color = Color(t.text), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("text", color = Color(t.muted), fontSize = 12.sp)
            }
            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(t.accent)), Alignment.Center) {
                if (on) Icon(Icons.Filled.Check, "Selected", Modifier.size(16.dp), tint = Color(readableOn(t.accent)))
            }
        }
        Row(Modifier.padding(top = 8.dp).height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.name, Modifier.weight(1f), color = Color(t.text), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (onEdit != null) {
                IconButton(onClick = { onEdit(t) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Edit, "Edit", Modifier.size(18.dp), tint = Color(t.text))
                }
            }
        }
    }
}

private enum class Part(val label: String) {
    Background("Background"), Surface("Surface (cards, chips)"), Accent("Accent"), Text("Text"), Muted("Secondary text")
}

private fun AppTheme.get(p: Part) = when (p) {
    Part.Background -> background; Part.Surface -> surface; Part.Accent -> accent; Part.Text -> text; Part.Muted -> muted
}

private fun AppTheme.with(p: Part, c: Long) = when (p) {
    Part.Background -> copy(background = c); Part.Surface -> copy(surface = c); Part.Accent -> copy(accent = c)
    Part.Text -> copy(text = c); Part.Muted -> copy(muted = c)
}

@Composable
private fun ThemeEditor(start: AppTheme, onClose: () -> Unit) {
    var t by remember { mutableStateOf(start) }
    var open by remember { mutableStateOf<Part?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val exists = Themes.custom.any { it.id == start.id }

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding().imePadding()) {
        TitleRow(if (exists) "Edit theme" else "New theme", onClose)
        Box(Modifier.padding(horizontal = 16.dp)) { Preview(t) }   // stays in view while you scroll
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            OutlinedTextField(
                value = t.name,
                onValueChange = { t = t.copy(name = it.take(30)) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (contrast(t.text, t.background) < 3.0 || contrast(t.text, t.surface) < 3.0) {
                Text("Text may be hard to read on these colors.", Modifier.padding(top = 8.dp), color = PinRed, fontSize = 13.sp)
            }
            Section("Colors")
            Part.entries.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable { open = if (open == p) null else p }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(t.get(p))).border(1.dp, Muted, CircleShape))
                    Text(p.label, Modifier.weight(1f).padding(start = 12.dp), fontSize = 16.sp)
                    Text(hex(t.get(p)), color = Muted, fontSize = 13.sp)
                }
                if (open == p) ColorPicker(p, t.get(p)) { t = t.with(p, it) }
            }
            Section("Images")
            Text("Corner roundness: ${t.radius}")
            Slider(value = t.radius.toFloat(), onValueChange = { t = t.copy(radius = it.roundToInt()) }, valueRange = 0f..28f)
            Text("Space between images: ${t.gap}")
            Slider(value = t.gap.toFloat(), onValueChange = { t = t.copy(gap = it.roundToInt()) }, valueRange = 0f..16f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Show titles under images", Modifier.weight(1f))
                Switch(checked = t.titles, onCheckedChange = { t = t.copy(titles = it) })
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                if (exists) TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    Themes.save(t.copy(name = t.name.trim().ifEmpty { "My theme" }))
                    onClose()
                }) { Text("Save and use") }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${start.name}?") },
            confirmButton = { TextButton(onClick = { Themes.delete(start.id); onClose() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun Preview(t: AppTheme) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(t.background))
            .border(1.dp, Muted.copy(alpha = 0.4f), RoundedCornerShape(20.dp)).padding(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(t.gap.dp)) {
            repeat(2) { i ->
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(t.radius.dp)).background(Color(t.surface)))
                    if (t.titles) Text("Image ${i + 1}", color = Color(t.text), fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Heading", color = Color(t.text), fontWeight = FontWeight.Bold)
                Text("Secondary text", color = Color(t.muted), fontSize = 12.sp)
            }
            Text(
                "Download",
                Modifier.clip(CircleShape).background(Color(t.accent)).padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color(readableOn(t.accent)), fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
        }
    }
}

private fun hex(c: Long) = String.format(java.util.Locale.US, "#%06X", c and 0xFFFFFF)

private fun hsvOf(c: Long) = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toInt(), it) }

/** Hue, saturation and brightness sliders plus a hex box. */
@Composable
private fun ColorPicker(part: Part, color: Long, onChange: (Long) -> Unit) {
    // the sliders keep their own values: a gray or black color would otherwise forget its hue
    var h by remember(part) { mutableFloatStateOf(hsvOf(color)[0]) }
    var s by remember(part) { mutableFloatStateOf(hsvOf(color)[1]) }
    var v by remember(part) { mutableFloatStateOf(hsvOf(color)[2]) }
    var typed by remember(part) { mutableStateOf(hex(color)) }

    fun fromSliders() {
        val c = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL
        typed = hex(c)
        onChange(c)
    }

    Column(Modifier.padding(horizontal = 12.dp)) {
        Text("Hue", fontSize = 13.sp, color = Muted)
        Slider(value = h, onValueChange = { h = it; fromSliders() }, valueRange = 0f..360f)
        Text("Saturation", fontSize = 13.sp, color = Muted)
        Slider(value = s, onValueChange = { s = it; fromSliders() })
        Text("Brightness", fontSize = 13.sp, color = Muted)
        Slider(value = v, onValueChange = { v = it; fromSliders() })
        OutlinedTextField(
            value = typed,
            onValueChange = { input ->
                typed = input.take(7)
                val digits = typed.removePrefix("#")
                val rgb = if (digits.length == 6) digits.toLongOrNull(16) else null
                if (rgb != null) {
                    val c = 0xFF000000L or rgb
                    val x = hsvOf(c)
                    h = x[0]; s = x[1]; v = x[2]
                    onChange(c)
                }
            },
            label = { Text("Hex") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Entry on the Account page. */
@Composable
fun ThemeRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp))
            .background(PinGray).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Palette, null)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Theme", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(Themes.current.name, fontSize = 13.sp, color = Muted)
        }
        Box(Modifier.size(22.dp).clip(CircleShape).background(PinRed))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}
