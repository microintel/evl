package com.microintel.evl.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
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
import java.time.LocalDate
import java.time.ZoneId

private val MODES = listOf(Triple("mixed", "Learn", Ic.mixed), Triple("flash", "Cards", Ic.cards), Triple("quiz", "Quiz", Ic.quiz), Triple("spell", "Spell", Ic.spell), Triple("reels", "Reels", Ic.reels))
private val MODE_ROWS = MODES.chunked(2)
private const val DAY = 86_400_000L

private val GUIDE_STEPS = listOf(
    "Learn the new words" to "Tap Reveal to see the meaning. Don't know it? Tap Again, it comes back until you get it.",
    "Review when words are due" to "Each word returns tomorrow, then a few days later. Right answers move it up.",
    "All words learnt" to "Get each word right once and it turns green. All green means the list is complete. Keep reviewing to master them."
)

/** Everything a word row needs, precomputed once per change. Equal rows are skipped on recomposition. */
@Immutable
private data class RowData(val id: String, val word: String, val level: String, val right: Int, val wrong: Int, val seen: Boolean, val pos: Int)

private fun nextReviewText(words: List<Word>): String {
    val t0 = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    var nd = Long.MAX_VALUE
    for (w in words) { val r = Store.rec(w.id) ?: continue; if (r.box < Store.MASTERED && r.due < nd) nd = r.due }
    if (nd == Long.MAX_VALUE) nd = 0L
    val days = maxOf(1L, Math.round((nd - t0).toDouble() / DAY))
    return if (days <= 1) "tomorrow" else "in $days days"
}

@Composable
private fun Guide(s: com.microintel.evl.data.ListStats) {
    val stage = if (s.learnt == s.total) 2 else if (s.new > 0) 0 else 1
    EvlCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Your plan", 16, bold = true)
            ListBar(s, thick = true)
            ListLegend(s)
            GUIDE_STEPS.forEachIndexed { i, (title, text) ->
                val done = i < stage || stage == 2
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (done) Bi(Ic.check, 16.dp, C.good)
                        T(title, 15, bold = true, color = if (done || i == stage) C.text else C.muted)
                    }
                    if (i == stage) Muted(text, 14, Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun Dock(nav: NavController, listId: Int, s: com.microintel.evl.data.ListStats, stage: Int, whenText: String) {
    Column(
        Modifier.fillMaxWidth().background(C.bg).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        fun plural(n: Int) = if (n == 1) "" else "s"
        if (stage == 2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Bi(Ic.check, 22.dp, C.good); Spacer(Modifier.width(8.dp)); T("List complete · ${s.mastered}/${s.total} mastered", 15, bold = true, color = C.good)
            }
            if (s.due > 0) EvlButton("Review ${s.due} due word${plural(s.due)}", { nav.navigate("study/$listId/mixed") }, wide = true, icon = Ic.review)
        } else if (s.new > 0) {
            EvlButton("Learn ${s.new} new word${plural(s.new)}", { nav.navigate("study/$listId/mixed") }, kind = BtnKind.Primary, wide = true, icon = Ic.play)
        } else if (s.due > 0) {
            EvlButton("Review ${s.due} due word${plural(s.due)}", { nav.navigate("study/$listId/mixed") }, kind = BtnKind.Primary, wide = true, icon = Ic.review)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Bi(Ic.review, 20.dp, C.muted)
                Column { T("Nothing due right now", 15, bold = true); Muted("Next review $whenText. Come back then.", 13) }
            }
        }
    }
}

/**
 * One word row. It takes only immutable data, reads no global state, and holds a single piece of state (open/closed),
 * so a change elsewhere on the screen never recomposes it unless its own data changed.
 */
@Composable
private fun WordRow(d: RowData) {
    var open by rememberSaveable(d.id) { mutableStateOf(false) }
    val shape = STACK_SHAPES[d.pos]
    Column(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, C.line, shape)) {
        Row(
            Modifier.fillMaxWidth().tap { open = !open }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusDot(d.level)
            T(d.word, 17, bold = true, modifier = Modifier.weight(1f))
            if (d.seen) Muted("${d.right}✓ ${d.wrong}✗", 13)
            FamilyButton(d.word)
            IconBtn(Ic.volume, { Speech.speak(d.word, true) })
        }
        if (open) WordDetail(d.id, d.word)
    }
}

/** Definition panel: its state and dictionary lookup exist only while a row is expanded. */
@Composable
private fun WordDetail(id: String, word: String) {
    var retry by remember { mutableIntStateOf(0) }
    var phase by remember { mutableIntStateOf(0) }        // 0 loading, 1 ready, 2 offline, 3 empty
    var entry by remember { mutableStateOf<Entry?>(null) }
    LaunchedEffect(retry) {
        Store.markOpened(id)
        phase = 0
        val d = Dictionary.lookup(word)
        entry = d
        phase = if (d != null) 1 else if (Dictionary.failed(word)) 2 else 3
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
        when (phase) {
            0 -> Skeleton()
            1 -> {
                val d = entry!!
                if (d.phonetic.isNotEmpty()) Muted(d.phonetic, 15)
                Spacer(Modifier.height(6.dp))
                DefBlock(d, 3)
            }
            2 -> StateView("error", "Offline", "Retry") { retry++ }
            else -> StateView("empty", "No entry")
        }
    }
}

@Composable
fun ListScreen(nav: NavController, id: Int) {
    val L = Words.list(id)
    if (L == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val ctx = LocalContext.current
    // only this list's counter: progress made elsewhere doesn't touch this screen
    val listRev = Store.listRev(id)
    val s = remember(L, listRev) { Store.listStats(L) }
    val stage = if (s.learnt == s.total) 2 else if (s.new > 0) 0 else 1
    val whenText = remember(L, listRev) { nextReviewText(L.words) }
    val rows = remember(L, listRev) {
        val n = L.words.size
        L.words.mapIndexed { i, w ->
            val r = Store.rec(w.id)
            RowData(w.id, w.word, Store.level(w.id), r?.right ?: 0, r?.wrong ?: 0, r != null, if (n == 1) 3 else if (i == 0) 0 else if (i == n - 1) 2 else 1)
        }
    }
    var practice by rememberSaveable { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)) {
            item(key = "back", contentType = "back") { BackLink("Lists") { nav.popBackStack() } }
            item(key = "head", contentType = "head") {
                Column(Modifier.padding(bottom = 14.dp)) {
                    T("List ${L.id}", 30, bold = true)
                    Muted("${s.read} opened · ${s.learnt} learnt · ${s.mastered} mastered", 15)
                }
            }
            item(key = "guide", contentType = "guide") { Guide(s) }
            item(key = "practice", contentType = "practice") {
                Column(Modifier.padding(top = 12.dp)) {
                    Row(Modifier.fillMaxWidth().tap { practice = !practice }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("Practise another way", 16, bold = true, modifier = Modifier.weight(1f))
                        Bi(Ic.chevron, 18.dp, C.muted, Modifier.rotate(if (practice) 90f else 0f))
                    }
                    if (practice) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            MODE_ROWS.forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { (mode, label, ic) ->
                                        EvlCard(Modifier.weight(1f), onClick = { nav.navigate(if (mode == "reels") "reelslist/${L.id}" else "study/${L.id}/$mode") }, pad = 14.dp) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Bi(ic, 24.dp, C.accent); T(label, 16, bold = true)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "wordsHeader", contentType = "wordsHeader") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Words", 20, bold = true, modifier = Modifier.weight(1f))
                    EvlButton("Reels", { nav.navigate("reelslist/${L.id}") }, kind = BtnKind.Ghost, icon = Ic.reels)
                    Spacer(Modifier.width(6.dp))
                    EvlButton("Copy words", { copyWords(ctx, L.words) }, kind = BtnKind.Ghost, icon = Ic.copy)
                }
            }
            items(rows, key = { it.id }, contentType = { "word" }) { WordRow(it) }
            item(key = "footer", contentType = "footer") {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvlButton("Reset this list", { confirmReset = true }, kind = BtnKind.Ghost)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        Dock(nav, L.id, s, stage, whenText)
    }

    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { T("Reset all progress for List ${L.id}?", 18, bold = true) },
        confirmButton = { TextButton(onClick = { confirmReset = false; Store.resetList(L.id); Toasts.show("Reset", "success") }) { T("Reset", 16, bold = true, color = C.bad) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { T("Cancel", 16, color = C.muted) } },
        containerColor = C.surface
    )
}
