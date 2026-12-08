package com.microintel.evl.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.Dictionary
import com.microintel.evl.data.Entry
import com.microintel.evl.data.Fx
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Word
import com.microintel.evl.data.Words
import com.microintel.evl.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private const val SECONDS = 60f

private class Q(val w: Word, val d: Entry, val options: List<Word>)

private class Engine {
    val all = Words.all()
    val buffer = ArrayList<Pair<Word, Entry>>()
    var filling = false
    var fails = 0
    var alive = true

    suspend fun pickWord(): Word {
        val pool = if (fails >= 4) {
            val local = withContext(Dispatchers.IO) { all.filter { Dictionary.peek(it.word) != null } }
            if (local.size >= 4) local else all
        } else all
        return pool.random()
    }

    suspend fun fill() {
        if (filling) return
        filling = true
        while (alive && buffer.size < 3 && fails < 12) {
            val w = pickWord()
            if (buffer.any { it.first.id == w.id }) continue
            val d = Dictionary.lookup(w.word)
            if (d != null && d.defs.isNotEmpty()) { fails = 0; buffer.add(w to d) } else fails++
        }
        filling = false
    }
}

@Composable
fun BlitzScreen(nav: NavController) {
    val eng = remember { Engine() }
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf("intro") }          // intro | play | end | offline
    var score by remember { mutableIntStateOf(0) }
    var left by remember { mutableFloatStateOf(SECONDS) }
    var running by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf<Q?>(null) }
    var picked by remember { mutableIntStateOf(-1) }
    var record by remember { mutableStateOf(false) }
    val anchors = remember { arrayOfNulls<Offset>(4) }

    DisposableEffect(Unit) {
        Fx.studying = true
        onDispose { eng.alive = false; Rewards.endSession(); Fx.studying = false }
    }
    LaunchedEffect(Unit) { eng.fill(); if (eng.buffer.isEmpty() && eng.fails >= 12) phase = "offline" }

    suspend fun show() {
        running = false; picked = -1; q = null
        while (eng.alive && eng.buffer.isEmpty()) {
            if (eng.fails >= 12 && !eng.filling) { phase = "offline"; return }
            scope.launch { eng.fill() }
            delay(120)
        }
        if (!eng.alive) return
        val (w, d) = eng.buffer.removeAt(0)
        scope.launch { eng.fill() }
        val options = (listOf(w) + eng.all.filter { it.id != w.id }.shuffled().take(3)).shuffled()
        q = Q(w, d, options)
        running = true
    }

    fun end() {
        running = false
        record = score > 0 && Rewards.setBest(score)
        Rewards.endSession()
        Rewards.sound("end")
        if (record) { Rewards.confetti(150); Rewards.banner("trophy", "New high score!", "$score words", 3200) } else if (score > 0) Rewards.confetti(40)
        phase = "end"
        if (score > 0) Rewards.sessionDone()
    }

    fun begin() {
        Rewards.beginSession()
        score = 0; left = SECONDS; phase = "play"
        scope.launch { show() }
    }

    // the clock only runs while a question is on screen
    LaunchedEffect(phase) {
        if (phase != "play") return@LaunchedEffect
        var lastShown = ceil(left.toDouble()).toInt()
        while (phase == "play") {
            delay(100)
            if (!running) continue
            left = maxOf(0f, left - 0.1f)
            val s = ceil(left - 1e-6).toInt()
            if (s != lastShown) { lastShown = s; if (s in 1..5) Rewards.sound("tick") }
            if (left <= 0f) { end(); break }
        }
    }

    fun pick(i: Int) {
        val cur = q ?: return
        if (picked >= 0 || !running) return
        picked = i; running = false
        val ok = cur.options[i].id == cur.w.id
        if (ok) score++
        Rewards.answered(ok, anchors[i])
        scope.launch { delay(if (ok) 350 else 750); if (eng.alive && left > 0f && phase == "play") show() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        when (phase) {
            "intro" -> {
                Row(Modifier.padding(8.dp)) { IconBtn(Ic.x, { nav.popBackStack() }, iconSize = 24.dp) }
                Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                    T("60", 96, bold = true, weight = FontWeight.ExtraBold, color = C.accent)
                    T("Timed challenge", 28, bold = true)
                    Muted("Pick the word that matches the meaning. As many as you can in 60 seconds.", 16, align = TextAlign.Center)
                    T("Best: ${Rewards.best}", 16, bold = true, color = C.warn)
                    EvlButton("Start", { begin() }, kind = BtnKind.Primary, wide = true)
                }
            }
            "offline" -> {
                Row(Modifier.padding(8.dp)) { IconBtn(Ic.x, { nav.popBackStack() }, iconSize = 24.dp) }
                StateView("error", "Offline", "Back") { nav.popBackStack() }
            }
            "play" -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconBtn(Ic.x, { nav.popBackStack() }, iconSize = 24.dp)
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(99.dp)).background(C.surface2)) {
                        Box(Modifier.fillMaxWidth((left / SECONDS).coerceIn(0f, 1f)).height(10.dp).background(C.accent))
                    }
                    T("${ceil(left - 1e-6).toInt()}", 20, bold = true, color = if (left <= 10f) C.bad else C.text, modifier = Modifier.width(36.dp), align = TextAlign.End)
                    T("$score", 20, bold = true, color = C.good, modifier = Modifier.width(32.dp), align = TextAlign.End)
                }
                val cur = q
                if (cur == null) StateView("loading")
                else Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val def = cur.d.defs[0]
                    EvlCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (def.pos.isNotEmpty()) Pos(def.pos)
                            T(maskWord(def.def, cur.w.word), 19)
                        }
                    }
                    cur.options.forEachIndexed { i, o ->
                        val right = picked >= 0 && o.id == cur.w.id
                        val wrong = picked == i && !right
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier.fillMaxWidth().height(58.dp).reportCenter { anchors[i] = it }.clip(shape)
                                .background(if (right) C.goodSoft else if (wrong) C.badSoft else C.surface)
                                .border(1.5.dp, if (right) C.good else if (wrong) C.bad else Color.Transparent, shape)
                                .tap { pick(i) }.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) { T(o.word, 18, weight = FontWeight.SemiBold, color = if (right) C.good else if (wrong) C.bad else C.text) }
                    }
                }
            }
            else -> {
                Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                    T("$score", 96, bold = true, weight = FontWeight.ExtraBold, color = C.accent)
                    T(if (score == 1) "word in 60 seconds" else "words in 60 seconds", 22, bold = true)
                    if (record) T("New high score!", 16, bold = true, color = C.good) else Muted("Best: ${Rewards.best}", 16)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        EvlButton("Play again", { begin() }, Modifier.weight(1f), kind = BtnKind.Primary)
                        EvlButton("Done", { nav.popBackStack() }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
