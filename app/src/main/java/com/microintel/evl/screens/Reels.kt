package com.microintel.evl.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.Dictionary
import com.microintel.evl.data.Entry
import com.microintel.evl.data.Fx
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Store
import com.microintel.evl.data.Word
import com.microintel.evl.data.Words
import com.microintel.evl.util.Speech
import com.microintel.evl.ui.*
import kotlinx.coroutines.launch
import org.json.JSONObject

private val PER_DAY = listOf(10, 20, 30, 50, 100)
private val PALETTE = listOf(0xFF2F45C9, 0xFF0F7A45, 0xFFA85F00, 0xFFB3325A, 0xFF6A35C2, 0xFF0C7585, 0xFF8A3B12, 0xFF2B5D8F).map { Color(it) }
private fun clampI(v: Int, lo: Int, hi: Int) = v.coerceIn(lo, hi)
private fun totalDays(pd: Int) = Math.ceil(Words.index.size / pd.toDouble()).toInt()

/** Remembered mode + serial position (stored in the meta table, key 'reels'). */
object ReelsPrefs {
    class Serial(val pd: Int, val a: Int, val b: Int, val idx: Int)
    var mode by mutableStateOf("random"); private set
    var serial by mutableStateOf<Serial?>(null); private set
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        try {
            Store.db.metaGet("reels")?.let { s ->
                val o = JSONObject(s)
                mode = if (o.optString("mode") == "serial") "serial" else "random"
                o.optJSONObject("serial")?.let { serial = Serial(it.optInt("pd"), it.optInt("a"), it.optInt("b"), it.optInt("idx")) }
            }
        } catch (_: Exception) { }
    }

    fun save(newMode: String = mode, newSerial: Serial? = serial, clearSerial: Boolean = false) {
        mode = newMode
        serial = if (clearSerial) null else newSerial
        val o = JSONObject().put("mode", mode)
        serial?.let { o.put("serial", JSONObject().put("pd", it.pd).put("a", it.a).put("b", it.b).put("idx", it.idx)) }
        val s = o.toString()
        Store.db.async({ Store.db.metaPut("reels", s) })
    }

    fun validSaved(s: Serial?) = s != null && s.idx >= 0 && s.idx < Words.index.size && s.pd > 0
}

@Composable
fun ReelsSetupScreen(nav: NavController) {
    ReelsPrefs.load()
    val mode = ReelsPrefs.mode
    var perDay by remember { mutableIntStateOf(Store.settings.goal) }
    var perText by remember { mutableStateOf(Store.settings.goal.toString()) }
    var fromT by remember { mutableStateOf("1") }
    var toT by remember { mutableStateOf(totalDays(Store.settings.goal).toString()) }
    val pd = clampI(perDay, 1, 500)
    val m = totalDays(pd)
    val f = clampI(fromT.toIntOrNull() ?: 1, 1, m); val t = clampI(toT.toIntOrNull() ?: m, 1, m)
    val a = minOf(f, t); val b = maxOf(f, t)
    val count = maxOf(0, minOf(b * pd, Words.index.size) - (a - 1) * pd)
    fun resetRange(newPd: Int) { perDay = newPd; perText = newPd.toString(); fromT = "1"; toT = totalDays(clampI(newPd, 1, 500)).toString() }

    Page {
        PageHead("Reels")
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Seg(listOf("random" to "Random", "serial" to "Serial"), mode, { ReelsPrefs.save(newMode = it) })
            val sv = ReelsPrefs.serial
            if (mode == "serial" && ReelsPrefs.validSaved(sv)) {
                sv!!
                val day = sv.idx / sv.pd + 1
                val total = maxOf(1, minOf(sv.b * sv.pd, Words.index.size) - (sv.a - 1) * sv.pd)
                val pos = minOf(total, sv.idx - (sv.a - 1) * sv.pd + 1)
                EvlCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("reelsplay/${sv.pd}/${sv.a}/${sv.b}/serial/${sv.idx}") }, border = C.accent) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { T("Continue", 16, bold = true); Muted("${Words.all()[sv.idx].word} · day $day · $pos/$total", 13) }
                        Bi(Ic.chevron, 20.dp, C.muted)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Eyebrow("Words per day")
                ChipRow {
                    PER_DAY.forEach { n -> Chip("$n", on = perDay == n, onClick = { resetRange(n) }) }
                }
                EvlInput(perText, { x ->
                    perText = x.filter { it.isDigit() }.take(3)
                    perText.toIntOrNull()?.let { v -> val c = clampI(v, 1, 500); perDay = c; fromT = "1"; toT = totalDays(c).toString() }
                }, "Custom words per day", keyboard = KeyboardType.Number)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Eyebrow("Days")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvlInput(fromT, { fromT = it.filter { c -> c.isDigit() }.take(3) }, "From", Modifier.weight(1f), keyboard = KeyboardType.Number, center = true)
                    T("–", 18, color = C.muted)
                    EvlInput(toT, { toT = it.filter { c -> c.isDigit() }.take(3) }, "To", Modifier.weight(1f), keyboard = KeyboardType.Number, center = true)
                }
            }
            Muted(if (count > 0) "$count words · ${if (mode == "serial") "in order" else "random"}" else "No words match", 15)
            EvlButton(if (mode == "serial") "Start from day $a" else "Start", {
                nav.navigate(if (mode == "serial") "reelsplay/$pd/$a/$b/serial/-1" else "reelsplay/$pd/$a/$b/random/-1")
            }, kind = BtnKind.Primary, wide = true, enabled = count > 0)
        }
    }
}

private class Pooled(val w: Word, val day: Int, val gi: Int)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReelsPlayScreen(nav: NavController, pdArg: Int, fromArg: Int, toArg: Int, serial: Boolean, start: Int, listId: Int = -1) {
    val pd = clampI(pdArg, 1, 500); val m = totalDays(pd)
    val a = clampI(minOf(fromArg, toArg), 1, m); val b = clampI(maxOf(fromArg, toArg), 1, m)
    var restart by remember { mutableIntStateOf(0) }
    val all = remember { Words.all() }
    val pool = remember {
        if (listId >= 0) (Words.list(listId)?.words ?: emptyList()).mapIndexed { i, w -> Pooled(w, listId, i) }   // reels for one list only
        else (((a - 1) * pd) until minOf(b * pd, all.size)).map { Pooled(all[it], it / pd + 1, it) }
    }
    if (pool.isEmpty()) { LaunchedEffect(Unit) { nav.popBackStack() }; return }

    key(restart) {
        val queue = remember { if (serial) pool else pool.shuffled() }
        val startAt = remember { if (serial && start >= 0 && restart == 0) maxOf(0, queue.indexOfFirst { it.gi == start }) else 0 }
        val pager = rememberPagerState(initialPage = startAt) { queue.size + 1 }
        var sound by remember { mutableStateOf(Store.settings.speech) }
        var today by remember { mutableIntStateOf(Rewards.reelsToday()) }
        var seenHere by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()

        DisposableEffect(Unit) {
            Fx.studying = true
            onDispose { if (seenHere >= 5) Rewards.sessionDone(); Fx.studying = false; Speech.stop() }
        }

        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { i ->   // after the swipe ends, not in the middle of it
                if (i >= queue.size) { if (serial && listId < 0) ReelsPrefs.save(clearSerial = true); Speech.stop(); return@collect }
                val seen = Rewards.reelSeen(queue[i].w.id)
                today = seen.first
                if (seen.second) { seenHere++; Rewards.float("+2 XP") }
                if (serial && listId < 0) ReelsPrefs.save(newSerial = ReelsPrefs.Serial(pd, a, b, queue[i].gi))
                if (i + 1 < queue.size) launch { Dictionary.lookup(queue[i + 1].w.word) }
                if (sound) Speech.speak(queue[i].w.word, true) else Speech.stop()
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VerticalPager(
                pager, Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,   // next reel is ready before you swipe
                flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.15f)   // a short swipe is enough
            ) { i ->
                if (i >= queue.size) EndReel(serial, queue.size, onAgain = { restart++ }, onDone = { nav.popBackStack() })
                else ReelPage(queue[i], PALETTE[i % PALETTE.size], showHint = i == startAt && pager.currentPage == startAt, label = if (listId >= 0) "List ${queue[i].day}" else "Day ${queue[i].day}")
            }
            // top bar
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconBtn(Ic.x, { nav.popBackStack() }, tint = Color.White, bg = Color(0x33000000), iconSize = 22.dp)
                val cur = minOf(pager.currentPage, queue.size - 1)
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(99.dp)).background(Color(0x40FFFFFF))) {
                    Box(Modifier.fillMaxWidth((cur + 1f) / queue.size).height(4.dp).background(Color.White))
                }
                Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x33000000)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Bi(biRes("stars"), 14.dp, Color.White); T(" $today today", 12, bold = true, color = Color.White)
                }
                T("${cur + 1} / ${queue.size}", 12, color = Color.White)
                IconBtn(if (sound) Ic.volume else Ic.mute, {
                    sound = !sound
                    if (!sound) Speech.stop() else if (pager.currentPage < queue.size) Speech.speak(queue[pager.currentPage].w.word, true)
                }, tint = Color.White, bg = Color(0x33000000), iconSize = 22.dp)
            }
        }
    }
}

@Composable
private fun ReelPage(item: Pooled, bg: Color, showHint: Boolean, label: String) {
    var entry by remember(item) { mutableStateOf<Entry?>(null) }
    var phase by remember(item) { mutableIntStateOf(0) }      // 0 loading, 1 ready, 2 offline, 3 none
    var retry by remember(item) { mutableIntStateOf(0) }
    LaunchedEffect(item, retry) {
        phase = 0
        val d = Dictionary.lookup(item.w.word)
        entry = d
        phase = if (d != null) 1 else if (Dictionary.failed(item.w.word)) 2 else 3
    }
    Box(Modifier.fillMaxSize().background(bg)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x2EFFFFFF)).padding(horizontal = 14.dp, vertical = 5.dp)) { T(label, 13, bold = true, color = Color.White, upper = true, letterSpacing = 0.8f) }
            T(item.w.word, 56, bold = true, color = Color.White, align = TextAlign.Center, weight = FontWeight.ExtraBold, letterSpacing = -1.5f, lineHeight = 60)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconBtn(Ic.volume, { Speech.speak(item.w.word, true) }, size = 56.dp, iconSize = 26.dp, tint = Color.White, bg = Color(0x2EFFFFFF))
                FamilyButton(item.w.word, 56.dp, 26.dp, Color.White, Color(0x2EFFFFFF))
            }
            when (phase) {
                0 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(3) { Box(Modifier.fillMaxWidth(if (it == 1) 0.8f else 1f).height(16.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x33FFFFFF))) }
                }
                1 -> {
                    val d = entry!!
                    if (d.phonetic.isNotEmpty()) T(d.phonetic, 17, color = Color.White.copy(alpha = 0.8f), align = TextAlign.Center)
                    d.defs.take(2).forEach { df ->
                        ReelBox { if (df.pos.isNotEmpty()) ReelPos(df.pos); T(df.def, 18, color = Color.White, modifier = Modifier.padding(top = 6.dp)); if (df.example.isNotEmpty()) T("“${df.example}”", 16, color = Color.White.copy(alpha = 0.78f), italic = true, modifier = Modifier.padding(top = 6.dp)) }
                    }
                    if (d.examples.isNotEmpty()) ReelBox { ReelPos("examples"); d.examples.forEach { T("“$it”", 16, color = Color.White.copy(alpha = 0.78f), italic = true, modifier = Modifier.padding(top = 6.dp)) } }
                }
                2 -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bi(Ic.alert, 20.dp, Color.White); T("Offline", 16, color = Color.White)
                    EvlButton("Retry", { retry++ })
                }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Bi(Ic.inbox, 20.dp, Color.White); T("No entry", 16, color = Color.White) }
            }
        }
        if (showHint) Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Bi(Ic.chevron, 22.dp, Color.White.copy(alpha = 0.8f), Modifier.rotate(-90f))
            T("Swipe up", 13, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun ReelBox(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x3D000000)).padding(horizontal = 16.dp, vertical = 14.dp)) { content() }
}

@Composable
private fun ReelPos(text: String) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x38FFFFFF)).padding(horizontal = 9.dp, vertical = 1.dp)) { T(text, 12, bold = true, color = Color.White) }
}

@Composable
private fun EndReel(serial: Boolean, n: Int, onAgain: () -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF111111)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        BigIcon(Ic.check)
        T("All done", 44, bold = true, color = Color.White, weight = FontWeight.ExtraBold)
        T(if (serial) "$n words, in order" else "$n words, none repeated", 17, color = Color.White.copy(alpha = 0.8f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EvlButton(if (serial) "Start over" else "Shuffle again", onAgain, kind = BtnKind.Primary)
            EvlButton("Done", onDone)
        }
    }
}
