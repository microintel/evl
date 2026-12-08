package com.microintel.evl.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.ListStats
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
    val listStats = remember(rev) { Words.lists.map { it.id to Store.listStats(it) } }
    var name by remember { mutableStateOf(s.name) }
    TestStore.load()
    val testRev = TestStore.rev
    val testAnswers = remember(testRev) { TestStore.answers.filterKeys { Words.index.containsKey(it) }.values.toList() }
    val testScores = remember(testRev) { TestStore.sessions.take(10).reversed().map { if (it.n > 0) it.known * 100 / it.n else 0 } }
    val unknownWords = remember(testRev) { Words.index.values.filter { TestStore.answers[it.id] == 0 }.map { it.word }.distinct() }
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
            // peak: open on the best moments
            val bestDay = remember(rev) { Store.recentDays(365).maxOf { it.reviewed } }
            val bestTest = remember(testRev) { TestStore.sessions.maxOfOrNull { if (it.n > 0) it.known * 100 / it.n else 0 } }
            PeakCard(bestDay, bestTest, Rewards.best)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EvlCard(Modifier.weight(1f), onClick = { nav.navigate("reels") }, pad = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ActionIco(Ic.reels)
                        T("Reels", 16, bold = true)
                        Muted("${Rewards.reelsToday()} today", 13)
                    }
                }
                ChestCard(tile = true, modifier = Modifier.weight(1f))
                EvlCard(Modifier.weight(1f), onClick = { nav.navigate("blitz") }, pad = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ActionIco(Ic.flame)
                        T("60 sec", 16, bold = true)
                        Muted("Best ${Rewards.best}", 13)
                    }
                }
            }
            XpCard()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Mastered", "${t.mastered}", "mastered", Modifier.weight(1f))
                StatCard("Learning", "${t.learning}", "learning", Modifier.weight(1f))
                StatCard("Not started", "${t.new}", "new", Modifier.weight(1f))
            }
            EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        T("Mastery", 16, bold = true)
                        Muted("${Math.round(t.mastered.toDouble() / maxOf(1, t.total) * 100)}%")
                    }
                    SegBar(t.mastered, t.learning, t.total, thick = true)
                }
            }
            OverallCard(listStats)
            val words = listStats.sumOf { it.second.total }
            val learnt = listStats.sumOf { it.second.learnt }
            val opened = listStats.sumOf { it.second.read }
            Breakdown("Words", listOf(Part("Known", learnt, C.good), Part("Unknown", opened - learnt, C.warn), Part("Not started", words - opened, C.line)))
            val done = listStats.count { it.second.learnt == it.second.total }
            val going = listStats.count { it.second.read > 0 && it.second.learnt < it.second.total }
            Breakdown("Lists", listOf(Part("Completed", done, C.good), Part("In progress", going, C.warn), Part("Not started", listStats.size - done - going, C.line)))
            val (catKnown, catViewed, catTotal) = categoryTotals()
            Breakdown("Categories", listOf(Part("Known", catKnown, C.good), Part("Viewed", catViewed, C.warn), Part("Not started", catTotal - catKnown - catViewed, C.line))) {
                EvlButton("Open categories", { nav.navigate("categories") }, wide = true, icon = Ic.lists)
            }
            val testKnown = testAnswers.count { it == 1 }
            Breakdown("Vocabulary test", listOf(Part("Known", testKnown, C.good), Part("Unknown", testAnswers.size - testKnown, C.warn), Part("Not tested", words - testAnswers.size, C.line))) {
                if (testScores.isEmpty()) Muted("Take a test in Tools to see your scores here.", 13)
                else ScoreChart(testScores)
                UnknownWords(unknownWords)
            }
            ListsChart(listStats) { nav.navigate("list/$it") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Day streak" to "${Rewards.streak()}").forEach { (l, v) -> StatBox(l, v, Modifier.weight(1f)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Accuracy" to (if (acc == null) "–" else "$acc%"), "Lists done" to "$completed/${Words.lists.size}").forEach { (l, v) -> StatBox(l, v, Modifier.weight(1f)) }
            }
            BadgesShelf()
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
                    ChipWrap { hard.forEach { r -> Chip("${r.word} · ${r.wrong}", onClick = { nav.navigate("list/${r.list}") }, iconEnd = Ic.x) } }
                }
            }
            // end: close on what went well and one easy next step
            val next = remember(rev) { Store.nextList() }
            val today = remember(rev) { Store.today().reviewed }
            EvlCard(Modifier.fillMaxWidth(), bg = C.goodSoft) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bi(Ic.checkCircle, 34.dp, C.good)
                    T(if (today > 0) "Nice work today" else "Ready when you are", 18, bold = true)
                    Muted(if (today > 0) "You practised $today ${if (today == 1) "answer" else "answers"} today." else "A few words is a good start.", 14, align = TextAlign.Center)
                    if (next != null) EvlButton("Continue List ${next.id}", { nav.navigate("list/${next.id}") }, kind = BtnKind.Primary, wide = true, icon = Ic.play)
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

/** Ring chart: share of all words learnt (answered right at least once). */
@Composable
private fun OverallCard(lists: List<Pair<Int, ListStats>>) {
    val total = lists.sumOf { it.second.total }
    val learnt = lists.sumOf { it.second.learnt }
    val pct = if (total > 0) learnt * 100 / total else 0
    EvlCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Ring(if (total > 0) learnt.toFloat() / total else 0f, track = C.surface2, fill = C.good)
                T(if (pct == 0 && learnt > 0) "<1%" else "$pct%", 22, bold = true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Overall completed", 16, bold = true)
                Muted("$learnt of $total words learnt", 14)
                Muted("${total - learnt} to go", 14)
            }
        }
    }
}

/** The high points so far, shown first. */
@Composable
private fun PeakCard(bestDay: Int, bestTest: Int?, bestBlitz: Int) {
    val peaks = listOfNotNull(
        if (bestDay > 0) "Most answers in a day" to "$bestDay" else null,
        bestTest?.let { "Best test score" to "$it%" },
        if (bestBlitz > 0) "Best Blitz score" to "$bestBlitz" else null
    )
    EvlCard(Modifier.fillMaxWidth(), bg = C.accentSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Bi(biRes("trophy"), 28.dp, C.warn)
                T("Your best moments", 18, bold = true)
            }
            if (peaks.isEmpty()) Muted("Answer your first word to set a record.", 14)
            else peaks.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Muted(label, 14, Modifier.weight(1f))
                    T(value, 24, bold = true)
                }
            }
        }
    }
}

private class Part(val label: String, val count: Int, val color: Color)

/** A stacked bar with a counted legend; all parts add up to the total. */
@Composable
private fun Breakdown(title: String, parts: List<Part>, extra: @Composable () -> Unit = {}) {
    val total = maxOf(1, parts.sumOf { it.count })
    EvlCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T(title, 16, bold = true)
            // the last part is the empty track of the bar
            BarBase(parts.dropLast(1).map { it.count.toFloat() / total to it.color }, true)
            parts.forEach {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(10.dp).height(10.dp).background(it.color, RoundedCornerShape(99.dp)))
                    Muted(it.label, 14, Modifier.weight(1f).padding(start = 8.dp))
                    T("${it.count}", 14, bold = true)
                }
            }
            extra()
        }
    }
}

/** Scores of the latest tests, oldest on the left. */
@Composable
private fun ScoreChart(scores: List<Int>) {
    Muted("Recent test scores", 13)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        scores.forEach { pct ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(6.dp)).background(C.surface2), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(pct / 100f).background(C.accent))
                }
                T("$pct%", 9, color = C.muted, maxLines = 1)
            }
        }
    }
}

/** One column per list, filled by the share of its words learnt. Tap a column to open that list. */
@Composable
private fun ListsChart(lists: List<Pair<Int, ListStats>>, onOpen: (Int) -> Unit) {
    EvlCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("Progress by list", 16, bold = true)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(lists, key = { it.first }) { (id, st) ->
                    val share = if (st.total > 0) st.learnt.toFloat() / st.total else 0f
                    Column(Modifier.width(32.dp).tap { onOpen(id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        T("${(share * 100).toInt()}%", 10, color = C.muted)
                        Box(Modifier.width(20.dp).height(100.dp).clip(RoundedCornerShape(6.dp)).background(C.surface2), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(share).background(C.good))
                        }
                        T("$id", 11, color = C.muted)
                    }
                }
            }
            Muted("List number below each bar. Swipe to see all.", 12)
        }
    }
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
