package com.microintel.evl.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.Dictionary
import com.microintel.evl.data.Entry
import com.microintel.evl.data.Store
import com.microintel.evl.data.Word
import com.microintel.evl.data.Words
import com.microintel.evl.ui.*
import com.microintel.evl.util.Speech
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

class TSession(var ts: Long, val day: Int, var n: Int, var known: Int)

/** Vocabulary test results: answers + finished sessions, stored in the meta table (key 'tests'). */
object TestStore {
    private const val KEY = "tests"
    val answers = HashMap<String, Int>()
    val sessions = ArrayList<TSession>()
    var rev by mutableIntStateOf(0); private set
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        try {
            Store.db.metaGet(KEY)?.let { s ->
                val o = JSONObject(s)
                o.optJSONObject("answers")?.let { a -> a.keys().forEach { k -> answers[k] = a.optInt(k) } }
                o.optJSONArray("sessions")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i); sessions.add(TSession(x.optLong("ts"), x.optInt("day"), x.optInt("n"), x.optInt("known"))) } }
            }
        } catch (_: Exception) { /* storage unavailable */ }
    }

    fun persist() {
        val a = JSONObject(); answers.forEach { (k, v) -> a.put(k, v) }
        val ss = JSONArray(); sessions.forEach { ss.put(JSONObject().put("ts", it.ts).put("day", it.day).put("n", it.n).put("known", it.known)) }
        val s = JSONObject().put("answers", a).put("sessions", ss).toString()
        Store.db.async({ Store.db.metaPut(KEY, s) })
        rev++
    }

    fun clear() { answers.clear(); sessions.clear(); persist() }
}

private fun pctText(a: Int, b: Int) = (if (b > 0) Math.round(a.toDouble() / b * 100) else 0).toString() + "%"
private fun dayWords(d: Int): List<Word> = Words.list(d)?.words ?: emptyList()

private class DayStat(val a: Int, val k: Int, val n: Int)
private fun dayStat(d: Int): DayStat {
    val ws = dayWords(d); var a = 0; var k = 0
    for (w in ws) { val v = TestStore.answers[w.id]; if (v != null) { a++; if (v == 1) k++ } }
    return DayStat(a, k, ws.size)
}

@Composable
fun TestHomeScreen(nav: NavController) {
    TestStore.load(); TestStore.rev
    var confirm by remember { mutableStateOf(false) }
    val days = Words.lists.size
    val size = Words.lists.firstOrNull()?.words?.size ?: 20
    var tested = 0; var known = 0
    for ((id, v) in TestStore.answers) { if (!Words.index.containsKey(id)) continue; tested++; if (v == 1) known++ }
    val total = Words.index.size
    val stats = (1..days).map { dayStat(it) }
    val next = stats.indexOfFirst { it.a < it.n } + 1

    Page {
        BackLink("Tools") { nav.popBackStack() }
        PageHead("Vocabulary test", "$days days · $size words each")
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.Bottom) { T("$known", 76, bold = true, weight = FontWeight.ExtraBold, lineHeight = 80); T(" / $total", 20, color = C.muted, weight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp)) }
                Muted(if (tested > 0) "words you know" else "Not tested yet")
                if (tested > 0) {
                    Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)).background(C.surface2)) {
                        Box(Modifier.fillMaxWidth(known.toFloat() / total).height(4.dp).background(C.accent))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Muted("${pctText(known, tested)} of tested", 13); Muted("$tested tested", 13); Muted("${total - tested} left", 13)
                    }
                }
            }
            EvlButton(if (tested == 0) "Start with Day 1" else if (next > 0) "Continue · Day $next" else "Test Day 1 again", { nav.navigate("test/run/${if (next > 0) next else 1}") }, kind = BtnKind.Primary, wide = true)
            Eyebrow("Choose a day")
            stats.chunked(6).forEachIndexed { row, chunk ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chunk.forEachIndexed { c, s ->
                        val day = row * 6 + c + 1
                        val full = s.a == s.n
                        val bg = if (full) (if (s.k == s.n) C.goodSoft else C.accentSoft) else C.surface
                        val bd = if (full) androidx.compose.ui.graphics.Color.Transparent else if (s.a > 0) C.accent else androidx.compose.ui.graphics.Color.Transparent
                        val shape = RoundedCornerShape(12.dp)
                        Column(
                            Modifier.weight(1f).clip(shape).background(bg).border(1.dp, bd, shape).tap { nav.navigate("test/run/$day") }.padding(top = 9.dp, bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) { T("$day", 15, weight = FontWeight.SemiBold); T(if (s.a > 0) pctText(s.k, s.a) else " ", 11, color = C.muted) }
                    }
                    repeat(6 - chunk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (TestStore.sessions.isNotEmpty()) {
                Eyebrow("Past tests")
                val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                TestStore.sessions.take(15).forEach { x ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) { T(if (x.day > 0) "Day ${x.day}" else "Full test", 15); Muted(fmt.format(Date(x.ts)), 12) }
                        Muted("${x.known} / ${x.n}"); T(pctText(x.known, x.n), 15, bold = true)
                    }
                }
            }
            if (tested > 0) EvlButton("Clear results", { confirm = true }, kind = BtnKind.Ghost, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, containerColor = C.surface,
        title = { T("Clear all test results?", 18, bold = true) },
        confirmButton = { TextButton(onClick = { confirm = false; TestStore.clear() }) { T("Clear", 16, bold = true, color = C.bad) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { T("Cancel", 16, color = C.muted) } }
    )
}

@Composable
fun TestRunScreen(nav: NavController, dayArg: Int) {
    TestStore.load()
    val days = Words.lists.size
    val day = dayArg.coerceIn(1, maxOf(1, days))
    val pick = remember(day) { dayWords(day).shuffled().map { it.id } }
    val n = pick.size
    if (n == 0) { androidx.compose.runtime.LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val mine = remember(day) { mutableStateMapOf<String, Int>() }
    var i by remember(day) { mutableIntStateOf(0) }
    var sess by remember(day) { mutableStateOf<TSession?>(null) }
    var meaning by remember(day, i) { mutableStateOf<Entry?>(null) }
    var meaningState by remember(day, i) { mutableIntStateOf(0) }    // 0 hidden, 1 loading, 2 shown
    val scope = rememberCoroutineScope()

    fun tally(): Pair<Int, Int> { var a = 0; var k = 0; for (id in pick) { val v = mine[id]; if (v != null) { a++; k += v } }; return a to k }
    fun saveSession() {
        val (a, k) = tally()
        if (a == 0) return
        val s = sess
        if (s == null) { val ns = TSession(System.currentTimeMillis(), day, a, k); sess = ns; TestStore.sessions.add(0, ns); while (TestStore.sessions.size > 60) TestStore.sessions.removeAt(TestStore.sessions.size - 1) }
        else { s.n = a; s.known = k }
        TestStore.persist()
    }
    DisposableEffect(day) { onDispose { saveSession() } }   // leaving early still saves what you answered

    fun go(to: Int) { i = to.coerceIn(0, n) ; if (i >= n) saveSession() }
    fun answer(yes: Boolean) { mine[pick[i]] = if (yes) 1 else 0; TestStore.answers[pick[i]] = if (yes) 1 else 0; TestStore.persist(); go(i + 1) }

    var overallKnown = 0; var overallTested = 0
    for ((id, v) in TestStore.answers) { if (!Words.index.containsKey(id)) continue; overallTested++; if (v == 1) overallKnown++ }
    val (ta, tk) = tally()

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted("Day $day · ${minOf(i + 1, n)} / $n", 15, Modifier.weight(1f))
            EvlButton("End", { nav.popBackStack() }, kind = BtnKind.Ghost)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)).background(C.surface2)) { Box(Modifier.fillMaxWidth(i.toFloat() / n).height(4.dp).background(C.accent)) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(if (ta > 0) pctText(tk, ta) else "–", 30, bold = true)
            Muted("$tk known · ${ta - tk} not yet", 13)
            Muted("Overall $overallKnown / ${Words.index.size} known", 13)
        }
        if (i >= n) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BigIcon(Ic.check)
                T("$tk / $ta", 44, bold = true)
                Muted("Day $day · ${pctText(tk, ta)}${if (ta < n) " · ${n - ta} skipped" else ""}", 15)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (day < days) EvlButton("Day ${day + 1}", { nav.navigate("test/run/${day + 1}") { popUpTo("test") } }, kind = BtnKind.Primary)
                    EvlButton("Done", { nav.popBackStack() })
                }
                EvlButton("Back", { go(i - 1) }, kind = BtnKind.Ghost, icon = Ic.back)
            }
        } else {
            val w = Words.index[pick[i]]!!
            val cur = mine[pick[i]]
            Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T(w.word, 44, bold = true, align = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvlButton("Listen", { Speech.speak(w.word, true) }, kind = BtnKind.Ghost, icon = Ic.volume)
                    if (meaningState == 0) EvlButton("Meaning", {
                        meaningState = 1
                        scope.launch { meaning = Dictionary.lookup(w.word); meaningState = 2 }
                    }, kind = BtnKind.Ghost)
                }
                if (meaningState == 1) StateView("loading")
                if (meaningState == 2) Box(Modifier.fillMaxWidth()) { DefBlock(meaning, 2, w.word) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvlButton("Don't know", { answer(false) }, Modifier.weight(1f), selected = cur == 0)
                    EvlButton("I know it", { answer(true) }, Modifier.weight(1f), kind = BtnKind.Primary, selected = cur == 1)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    EvlButton("Back", { go(i - 1) }, kind = BtnKind.Ghost, enabled = i > 0, icon = Ic.back)
                    EvlButton(if (cur == null) "Skip" else "Next", { go(i + 1) }, kind = BtnKind.Ghost, iconEnd = Ic.chevron)
                }
            }
        }
    }
}
