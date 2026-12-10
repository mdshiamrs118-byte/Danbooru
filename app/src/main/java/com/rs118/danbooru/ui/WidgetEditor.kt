package com.rs118.danbooru.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.asPostQuery
import com.rs118.danbooru.widget.WidgetConfig
import com.rs118.danbooru.widget.WidgetEngine

private val GRIDS = listOf(1 to 1, 2 to 2, 2 to 3, 3 to 3, 4 to 4)
private val REFRESH = listOf("Off" to 0L, "1 min" to 60L, "5 min" to 300L, "1 hour" to 3600L, "Daily" to 86400L)
private val SOURCES = listOf("all" to "Home", "foryou" to "For You", "saved" to "Saved", "favorites" to "Favorites", "tags" to "Tags")
private val UNITS = listOf("seconds" to 1L, "minutes" to 60L, "hours" to 3600L)

/** The settings of one widget: where its pictures come from, the grid, how it changes and the arrows. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun WidgetEditor(title: String, initial: WidgetConfig, onSave: (WidgetConfig) -> Unit, onBack: () -> Unit) {
    var source by remember { mutableStateOf(initial.source) }
    var tags by remember { mutableStateOf(initial.tags) }
    var customGrid by remember { mutableStateOf(GRIDS.none { it == initial.cols to initial.rows }) }
    var cols by remember { mutableStateOf(initial.cols.toString()) }
    var rows by remember { mutableStateOf(initial.rows.toString()) }
    var random by remember { mutableStateOf(initial.random) }
    var arrows by remember { mutableStateOf(initial.arrows) }

    // refresh: one of the presets (index), or custom (-1)
    val presetIndex = REFRESH.indexOfFirst { it.second == initial.refreshSec }
    var refresh by remember { mutableIntStateOf(presetIndex) }
    val unit0 = UNITS.indexOfLast { initial.refreshSec > 0 && initial.refreshSec % it.second == 0L }.coerceAtLeast(0)
    var unit by remember { mutableIntStateOf(unit0) }
    var amount by remember { mutableStateOf(if (initial.refreshSec > 0) (initial.refreshSec / UNITS[unit0].second).toString() else "10") }

    val colsN = cols.toIntOrNull()?.coerceIn(1, 8) ?: 1
    val rowsN = rows.toIntOrNull()?.coerceIn(1, 8) ?: 1
    val refreshSec = if (refresh >= 0) REFRESH[refresh].second
    else ((amount.toLongOrNull() ?: 1L) * UNITS[unit].second).coerceAtLeast(WidgetEngine.MIN_REFRESH_SEC)
    val tagsOk = source != "tags" || asPostQuery(tags).isNotEmpty()

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar(title, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SectionHeader("Pictures from")
            FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SOURCES.forEach { (k, label) -> Choice(label, source == k) { source = k } }
            }
            if (source == "tags") {
                OutlinedTextField(
                    value = tags, onValueChange = { tags = it },
                    label = { Text("Tags (separate with spaces)") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                )
            }
            if (source == "favorites") {
                Text("Needs you to be logged in.", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 13.sp, color = Muted)
            }

            SectionHeader("Grid (columns × rows)")
            FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GRIDS.forEach { (c, r) ->
                    Choice("$c×$r", !customGrid && colsN == c && rowsN == r) { customGrid = false; cols = "$c"; rows = "$r" }
                }
                Choice("Custom", customGrid) { customGrid = true }
            }
            if (customGrid) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        cols, { cols = it.filter(Char::isDigit).take(1) }, Modifier.weight(1f), label = { Text("Columns (1-8)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        rows, { rows = it.filter(Char::isDigit).take(1) }, Modifier.weight(1f), label = { Text("Rows (1-8)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }

            SectionHeader("On refresh")
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("Next pictures", !random) { random = false }
                Choice("Random pictures", random) { random = true }
            }

            SectionHeader("Refresh every")
            FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                REFRESH.forEachIndexed { i, (label, _) -> Choice(label, refresh == i) { refresh = i } }
                Choice("Custom", refresh < 0) { refresh = -1 }
            }
            if (refresh < 0) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        amount, { amount = it.filter(Char::isDigit).take(6) }, Modifier.weight(1f), label = { Text("Every") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UNITS.forEachIndexed { i, (label, _) -> Choice(label, unit == i) { unit = i } }
                }
            }
            Text(
                "Android decides the exact time. Short times are not exact, and nothing changes while the phone sleeps. " +
                    "The shortest is ${WidgetEngine.MIN_REFRESH_SEC} seconds. With Off, change it with the arrows or from the Widgets page.",
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = Muted,
            )

            SectionHeader("Controls")
            SwitchRow("Arrows", "Left and right arrows and a refresh button on the widget", arrows) { arrows = it }
            Text(
                "Swiping a widget is not possible: Android only lets widgets react to taps.",
                Modifier.padding(horizontal = 24.dp, vertical = 4.dp), fontSize = 13.sp, color = Muted,
            )
        }
        Button(
            onClick = {
                val reset = source != initial.source || (source == "tags" && asPostQuery(tags) != asPostQuery(initial.tags)) ||
                    colsN != initial.cols || rowsN != initial.rows
                val cfg = initial.copy(
                    source = source, tags = asPostQuery(tags), cols = colsN, rows = rowsN, random = random,
                    arrows = arrows, refreshSec = refreshSec,
                )
                onSave(if (reset) cfg.copy(start = 0, picks = emptyList(), fetchedAt = 0) else cfg)
            },
            enabled = tagsOk,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
        ) { Text("Save") }
    }
}
