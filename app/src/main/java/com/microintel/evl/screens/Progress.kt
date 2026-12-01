package com.microintel.evl.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Store
import com.microintel.evl.data.Words
import com.microintel.evl.ui.*
import org.json.JSONObject
import java.time.DayOfWeek

private val LEVELS = listOf("Relearn", "Seen", "Familiar", "Almost", "Mastered", "Solid")
private val GOALS = listOf(10, 20, 30, 50, 100)

@Composable
fun ProgressScreen(nav: NavController) {
    val rev = Store.rev
    val ctx = LocalContext.current
    val s = Store.settings
    // statistics are computed once per progress change, not on every recomposition
    val t = remember(rev) { Store.totals() }
    val acc = remember(rev) { Store.accuracy() }
    val days = remember(rev) { Store.recentDays(14) }
    val maxDay = remember(days) { maxOf(1, days.maxOf { it.reviewed }) }
    val boxes = remember(rev) { Store.boxCounts() }
    val maxBox = remember(boxes) { maxOf(1, boxes.max()) }
    val hard = remember(rev) { Store.hardest(10) }
    val completed = remember(rev) { Words.lists.count { Store.listStats(it).learnt == it.words.size } }
    var name by remember { mutableStateOf(s.name) }
    var confirmReset by remember { mutableStateOf(false) }

    fun slug(n: String) = n.trim().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-')

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.exportData().toString(2).toByteArray()) }
            Toasts.show("Exported", "success")
        } catch (_: Exception) { Toasts.show("Failed", "error") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            val n = Store.importData(JSONObject(text))
            val who = Store.settings.name
            name = who
            Toasts.show(if (who.isNotEmpty()) "$n imported for $who" else "$n imported", "success")
        } catch (_: Exception) { Toasts.show("Import failed", "error") }
    }

    Page {
        PageHead("Progress")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Mastered" to "${t.mastered}", "Day streak" to "${Rewards.streak()}").forEach { (l, v) -> StatBox(l, v, Modifier.weight(1f)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Accuracy" to (if (acc == null) "–" else "$acc%"), "Lists done" to "$completed/${Words.lists.size}").forEach { (l, v) -> StatBox(l, v, Modifier.weight(1f)) }
            }
            XpCard()
            BadgesShelf()
            EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { T("Mastery", 16, bold = true); Muted("${t.mastered} mastered · ${t.learning} learning · ${t.new} new", 12) }
                    SegBar(t.mastered, t.learning, t.total, thick = true)
                }
            }
            EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Last 14 days", 16, bold = true)
                    if (days.none { it.reviewed > 0 }) StateView("empty", "No activity")
                    else Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                        days.forEach { d ->
                            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                                    Box(Modifier.fillMaxWidth().fillMaxHeight(maxOf(0.04f, d.reviewed.toFloat() / maxDay)).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                        .background(if (d.reviewed > 0) C.accent else C.surface2))
                                }
                                val ch = when (d.day.dayOfWeek) { DayOfWeek.SUNDAY -> "S"; DayOfWeek.MONDAY -> "M"; DayOfWeek.TUESDAY, DayOfWeek.THURSDAY -> "T"; DayOfWeek.WEDNESDAY -> "W"; DayOfWeek.FRIDAY -> "F"; else -> "S" }
                                T(ch, 11, color = C.muted)
                            }
                        }
                    }
                }
            }
            EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Word levels", 16, bold = true)
                    LEVELS.forEachIndexed { i, label ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Muted(label, 14, Modifier.width(76.dp))
                            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(C.surface2)) {
                                Box(Modifier.fillMaxWidth(boxes[i].toFloat() / maxBox).height(6.dp).background(if (i >= Store.MASTERED) C.good else C.warn))
                            }
                            T("${boxes[i]}", 13, modifier = Modifier.width(36.dp), align = TextAlign.End)
                        }
                    }
                }
            }
            if (hard.isNotEmpty()) EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Trickiest words", 16, bold = true)
                    ChipWrap { hard.forEach { r -> Chip("${r.word} · ${r.wrong}✗", onClick = { nav.navigate("list/${r.list}") }) } }
                }
            }
            T("Settings", 20, bold = true, modifier = Modifier.padding(top = 6.dp))
            EvlCard(Modifier.fillMaxWidth(), pad = 0.dp) {
                Column {
                    SettingRow("Name") {
                        EvlInput(name, { name = it.take(40); Store.setName(name.trim()) }, "Your name", Modifier.width(170.dp), onDone = { Store.setName(name.trim()) }, ime = androidx.compose.ui.text.input.ImeAction.Done, autoCorrect = false)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                    SettingRow("Daily goal") { Seg(GOALS.map { it to "$it" }, s.goal, { Store.setGoal(it) }) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                    SettingRow("Audio") { EvlSwitch(s.speech) { Store.setSpeech(it) } }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                    SettingRow("Theme") { Seg(listOf("light" to "White", "dark" to "Black"), s.theme, { Store.setTheme(it) }) }
                }
            }
            EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    T("Backup", 16, bold = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EvlButton("Export", {
                            val nm = name.trim()
                            if (nm != Store.settings.name) Store.setName(nm)
                            val sl = slug(nm)
                            exporter.launch("evl-backup-${if (sl.isNotEmpty()) "$sl-" else ""}${Store.dayKey()}.json")
                        }, Modifier.weight(1f))
                        EvlButton("Import", { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }, Modifier.weight(1f))
                        EvlButton("Reset all", { confirmReset = true }, Modifier.weight(1f), kind = BtnKind.Bad)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row { T("EVL", 14, bold = true, color = C.muted); T(" · English Vocabulary Learning", 14, color = C.muted) }
                Muted("Developed by Microintel", 14)
            }
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false }, containerColor = C.surface,
        title = { T("Erase all progress?", 18, bold = true) },
        confirmButton = { TextButton(onClick = { confirmReset = false; Store.resetAll(); Toasts.show("Reset", "success") }) { T("Erase", 16, bold = true, color = C.bad) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { T("Cancel", 16, color = C.muted) } }
    )
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier) {
    EvlCard(modifier, pad = 14.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { T(value, 26, bold = true); Muted(label, 13) }
    }
}

@Composable
private fun SettingRow(label: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, 16, modifier = Modifier.weight(1f, fill = true), weight = FontWeight.Medium)
        control()
    }
}
