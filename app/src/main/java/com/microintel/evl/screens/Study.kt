package com.microintel.evl.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.Dictionary
import com.microintel.evl.data.Entry
import com.microintel.evl.data.Fx
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Store
import com.microintel.evl.data.Word
import com.microintel.evl.data.Words
import com.microintel.evl.ui.*
import com.microintel.evl.util.Speech
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Hides the target word inside its own definition. */
fun maskWord(text: String, word: String): String {
    val root = word.take(maxOf(3, word.length - 3))
    return Regex("\\b" + Regex.escape(root) + "\\w*", RegexOption.IGNORE_CASE).replace(text, "_____")
}

private class Item(val id: String, val first: Boolean)
private class Cur(val item: Item, val word: Word, val def: Entry?, val kind: String)

private class Session(val ids: List<String>, val mode: String) {
    var queue = ids.shuffled().map { Item(it, true) }.toMutableList()
    var qsize by mutableIntStateOf(queue.size)
    var idx by mutableIntStateOf(0)
    var gen by mutableIntStateOf(0)
    var right = 0; var wrong = 0
    val missed = ArrayList<String>()
    var retried = false
    var cur by mutableStateOf<Cur?>(null)
    var done by mutableStateOf(false)

    fun answer(item: Item, ok: Boolean, anchor: Offset?) {
        if (!item.first) return
        Store.record(item.id, ok)
        Rewards.answered(ok, anchor)
        if (ok) right++ else { wrong++; missed.add(item.id); queue.add(Item(item.id, false)); qsize = queue.size }
    }

    fun advance() { idx++ }

    fun retry() {
        retried = true
        queue = missed.distinct().map { Item(it, false) }.toMutableList(); qsize = queue.size
        idx = 0; right = 0; wrong = 0; missed.clear(); done = false; cur = null; gen++
    }
}

@Composable
fun StudyScreen(nav: NavController, list: String, mode: String) {
    val isReview = list == "review"
    val ids: List<String> = remember {
        if (isReview) Store.dueIds().take(30)
        else {
            val L = Words.list(list.toIntOrNull() ?: -1)
            if (L == null) emptyList() else L.words.map { it.id }.filter { Store.status(it) == "new" || Store.isDue(it) }.ifEmpty { L.words.map { it.id } }
        }
    }
    if (ids.isEmpty()) { LaunchedEffect(Unit) { nav.popBackStack() }; return }

    val s = remember { Session(ids, mode) }
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }

    DisposableEffect(Unit) {
        Fx.studying = true
        Fx.popupsLow = true
        Rewards.beginSession()
        onDispose { Rewards.endSession(); Fx.studying = false; Fx.popupsLow = false; Speech.stop() }
    }
    LaunchedEffect(Fx.shakeTick) {
        if (Fx.shakeTick > 0) for (x in listOf(-12f, 12f, -9f, 9f, -4f, 0f)) shake.animateTo(x, tween(70))
    }

    // load the next card
    LaunchedEffect(s.idx, s.gen) {
        if (s.idx >= s.queue.size) { s.cur = null; s.done = true; return@LaunchedEffect }
        val item = s.queue[s.idx]
        val w = Words.index[item.id] ?: return@LaunchedEffect
        val r = Store.rec(item.id)
        var kind = if (s.mode == "mixed") (if (r == null || r.box <= 1) "flash" else if (r.box <= 3) "quiz" else "spell") else s.mode
        s.cur = null
        val def = Dictionary.lookup(w.word)
        if (kind == "quiz" && def == null) kind = "spell"
        val upcoming = s.queue.drop(s.idx + 1).take(3).mapNotNull { Words.index[it.id]?.word }
        launch { Dictionary.prefetch(upcoming); upcoming.forEach { Speech.preload(it) } }
        Store.markOpened(item.id)
        Rewards.beginWord(item.first)
        s.cur = Cur(item, w, def, kind)
    }

    LaunchedEffect(s.done) {
        if (s.done) {
            Speech.stop()
            val total = s.right + s.wrong
            val acc = if (total > 0) Math.round(s.right.toDouble() / total * 100).toInt() else 0
            Rewards.completeSession(acc, total, s.mode, !s.retried)
            Rewards.starSounds(Rewards.stars(acc)).forEach { t -> launch { delay(t); Rewards.sound("star") } }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        if (!s.done) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBtn(Ic.x, { nav.popBackStack() }, iconSize = 24.dp)
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(99.dp)).background(C.surface2)) {
                    Box(Modifier.fillMaxWidth(if (s.qsize > 0) s.idx.toFloat() / s.qsize else 0f).height(10.dp).background(C.accent))
                }
                XpChip()
                Muted("${minOf(s.idx + 1, s.qsize)}/${s.qsize}", 13, Modifier.width(44.dp), TextAlign.End)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().offset(x = shake.value.dp)) {
            val cur = s.cur
            if (s.done) Summary(s, nav)
            else if (cur == null) Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Skeleton(1); Skeleton(3) }
            else key(cur) {
                when (cur.kind) {
                    "quiz" -> QuizCard(s, cur)
                    "spell" -> SpellCard(s, cur)
                    else -> FlashCard(s, cur)
                }
            }
        }
    }
}

/* ---------- flashcard ---------- */
@Composable
private fun FlashCard(s: Session, cur: Cur) {
    var revealed by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Offset?>(null) }
    val w = cur.word
    LaunchedEffect(Unit) { Speech.speak(w.word) }
    fun done(ok: Boolean) { s.answer(cur.item, ok, anchor); s.advance() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            EvlCard(Modifier.fillMaxWidth().reportCenter { anchor = it }.tap { revealed = true }, pad = 24.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(w.word, 44, bold = true, align = TextAlign.Center, letterSpacing = -1f)
                    if (!cur.def?.phonetic.isNullOrEmpty()) Muted(cur.def!!.phonetic, 17)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                        IconBtn(Ic.volume, { Speech.speak(w.word, true) }, size = 56.dp, iconSize = 26.dp, tint = C.accent, bg = C.surface2)
                        FamilyButton(w.word, 56.dp, 26.dp, C.accent, C.surface2)
                    }
                    if (revealed) {
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.bg).padding(16.dp)) { DefBlock(cur.def, 2, w.word) }
                    }
                }
            }
            Muted(if (!revealed) "Don't know it? That's fine. Tap Reveal to see the meaning." else "Again: show it again soon · Know: got it", 14, align = TextAlign.Center)
        }
        if (!revealed) EvlButton("Reveal", { revealed = true }, kind = BtnKind.Primary, wide = true)
        else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EvlButton("Again", { done(false) }, Modifier.weight(1f), kind = BtnKind.Bad)
            EvlButton("Know", { done(true) }, Modifier.weight(1f), kind = BtnKind.Good)
        }
    }
}

/* ---------- quiz ---------- */
@Composable
private fun QuizCard(s: Session, cur: Cur) {
    val w = cur.word
    val defs = cur.def!!.defs
    var meaning by remember { mutableIntStateOf(0) }     // which meaning of the same word is shown
    val d = defs[meaning]
    val options = remember { (listOf(w) + (Words.list(w.list)!!.words.filter { it.id != w.id }.shuffled().take(3))).shuffled() }
    var picked by remember { mutableStateOf(-1) }
    val anchors = remember { arrayOfNulls<Offset>(4) }
    val scope = rememberCoroutineScope()

    fun pick(i: Int) {
        if (picked >= 0) return
        picked = i
        val ok = options[i].id == w.id
        s.answer(cur.item, ok, anchors[i])
        if (ok) { Speech.speak(w.word); scope.launch { delay(800); if (s.cur === cur) s.advance() } }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (d.pos.isNotEmpty()) Pos(d.pos)
                    T(maskWord(d.def, w.word), 19)
                    if (d.example.isNotEmpty()) T("“${maskWord(d.example, w.word)}”", 15, color = C.muted, italic = true)
                    if (defs.size > 1) EvlButton("Another meaning (${meaning + 1}/${defs.size})", { meaning = (meaning + 1) % defs.size }, wide = true, icon = Ic.review)
                }
            }
            options.forEachIndexed { i, o ->
                val right = picked >= 0 && o.id == w.id
                val wrong = picked == i && !right
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().height(58.dp).reportCenter { anchors[i] = it }.clip(shape)
                        .background(if (right) C.goodSoft else if (wrong) C.badSoft else C.surface)
                        .border(1.5.dp, if (right) C.good else if (wrong) C.bad else Color.Transparent, shape)
                        .tap { pick(i) }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) { T(o.word, 18, weight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = if (right) C.good else if (wrong) C.bad else C.text) }
            }
        }
        if (picked >= 0 && options[picked].id != w.id) EvlButton("Continue", { s.advance() }, kind = BtnKind.Primary, wide = true)
    }
}

/* ---------- spelling ---------- */
@Composable
private fun SpellCard(s: Session, cur: Cur) {
    val w = cur.word
    val d = cur.def?.defs?.firstOrNull()
    val target = w.word.lowercase().replace(Regex("\\s+"), " ")
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }      // null = not checked, "ok" or the wrong guess (maybe empty)
    var locked by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Offset?>(null) }
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { delay(250); Speech.speak(w.word); }
    LaunchedEffect(Unit) { delay(60); try { focus.requestFocus() } catch (_: Exception) {} }

    fun check(skip: Boolean) {
        if (locked) return
        val guess = text.trim().lowercase().replace(Regex("\\s+"), " ")
        if (!skip && guess.isEmpty()) return
        locked = true
        val ok = !skip && guess == target
        s.answer(cur.item, ok, anchor)
        if (ok) { result = "ok"; scope.launch { delay(800); if (s.cur === cur) s.advance() } }
        else { result = if (skip) "" else guess; fm.clearFocus() }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBtn(Ic.volume, { Speech.speak(w.word, true) }, size = 88.dp, iconSize = 38.dp, tint = C.accent, bg = C.accentSoft)
            Muted("${w.word.length} letters", 15)
            if (d != null) EvlCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (d.pos.isNotEmpty()) Pos(d.pos)
                    T(maskWord(d.def, w.word), 19)
                }
            }
            EvlInput(text, { if (!locked) text = it }, "Type", Modifier.reportCenter { anchor = it }, ime = ImeAction.Done, onDone = { check(false) },
                autoCorrect = false, enabled = !locked, textSize = 20, center = true, focusRequester = focus)
            val r = result
            if (r == "ok") T("Correct", 22, bold = true, color = C.good)
            else if (r != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (r.isNotEmpty()) T(r, 20, color = C.muted)
                T(w.word, 22, bold = true, color = C.bad)
            }
        }
        if (r0(result)) EvlButton("Continue", { s.advance() }, kind = BtnKind.Primary, wide = true)
        else if (result == null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EvlButton("Skip", { check(true) }, Modifier.weight(1f), kind = BtnKind.Ghost)
            EvlButton("Check", { check(false) }, Modifier.weight(1f), kind = BtnKind.Primary)
        }
    }
}

private fun r0(result: String?) = result != null && result != "ok"

/* ---------- summary ---------- */
@Composable
private fun Summary(s: Session, nav: NavController) {
    val total = s.right + s.wrong
    val acc = if (total > 0) Math.round(s.right.toDouble() / total * 100).toInt() else 0
    val missed = s.missed.distinct()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(16.dp))
        BigIcon(Ic.check)
        T("Done", 22, bold = true)
        StarsRow(acc)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Accuracy" to "$acc%", "Right" to "${s.right}", "Missed" to "${s.wrong}").forEach { (l, v) ->
                EvlCard(Modifier.weight(1f), pad = 14.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { T(v, 26, bold = true); Muted(l, 13) }
                }
            }
        }
        if (missed.isNotEmpty()) EvlCard(Modifier.fillMaxWidth()) { ChipWrap { missed.forEach { Chip(Words.index[it]?.word ?: it) } } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            if (missed.isNotEmpty()) EvlButton("Retry missed", { s.retry() }, Modifier.weight(1f))
            EvlButton("Done", { nav.popBackStack() }, Modifier.weight(1f), kind = BtnKind.Primary)
        }
    }
}
