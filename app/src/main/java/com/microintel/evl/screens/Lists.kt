package com.microintel.evl.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.microintel.evl.data.ListStats
import com.microintel.evl.data.Store
import com.microintel.evl.data.Word
import com.microintel.evl.data.WordList
import com.microintel.evl.data.Words
import com.microintel.evl.ui.*

/** Copies a list's words to the clipboard (comma separated) and confirms with a toast. */
fun copyWords(ctx: Context, words: List<Word>, label: String = "words") {
    try {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("EVL words", words.joinToString(",") { it.word }))
        Toasts.show("Copied ${words.size} $label", "success")
    } catch (_: Exception) { Toasts.show("Copy failed", "error") }
}

/** Lower-cased word index built once, so typing in Search doesn't re-lowercase 8,000 words per keystroke. */
private val SEARCH_INDEX: List<Pair<Word, String>> by lazy { Words.index.values.map { it to it.word.lowercase() } }

/** Shapes for rows stacked into one card: 0 first, 1 middle, 2 last, 3 only. Created once, shared by all rows. */
internal val STACK_SHAPES = arrayOf(
    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
    RoundedCornerShape(0.dp),
    RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
    RoundedCornerShape(18.dp)
)

@Immutable
private data class HitRow(val id: String, val word: String, val list: Int, val level: String, val pos: Int)

private val FILTERS = listOf("all" to "All", "progress" to "In progress", "new" to "Not started", "done" to "Completed")

/** Plain search / text input styled like the web app's .input. */
@Composable
fun EvlInput(
    value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    leading: Int? = null, keyboard: KeyboardType = KeyboardType.Text, ime: ImeAction = ImeAction.Default,
    onDone: (() -> Unit)? = null, autoCorrect: Boolean = true, singleLine: Boolean = true, enabled: Boolean = true, textSize: Int = 16, center: Boolean = false,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().height(50.dp).clip(shape).background(C.surface).border(1.dp, C.line, shape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) { Bi(leading, 20.dp, C.muted); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f), contentAlignment = if (center) Alignment.Center else Alignment.CenterStart) {
            if (value.isEmpty()) T(placeholder, textSize, color = C.muted)
            BasicTextField(
                value = value, onValueChange = onChange, enabled = enabled, singleLine = singleLine,
                textStyle = TextStyle(color = C.text, fontSize = textSize.sp, textAlign = if (center) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start),
                cursorBrush = SolidColor(C.accent),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime, autoCorrectEnabled = autoCorrect),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }, onSearch = { onDone?.invoke() }, onGo = { onDone?.invoke() }),
                modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            )
        }
    }
}

/** One search result row: kept deliberately light (no card wrapper, no nested layouts). */
@Composable
private fun HitItem(h: HitRow, nav: NavController) {
    val shape = STACK_SHAPES[h.pos]
    Row(
        Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, C.line, shape)
            .tap { nav.navigate("list/${h.list}") }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatusDot(h.level)
        T(h.word, 17, bold = true, modifier = Modifier.weight(1f))
        Muted("List ${h.list}", 13)
        Bi(Ic.chevron, 18.dp, C.muted)
    }
}

/** One list card. Takes only the list and its (equality-comparable) stats, so unchanged cards are skipped. */
@Composable
private fun ListCard(l: WordList, s: ListStats, nav: NavController, ctx: Context) {
    val complete = s.learnt == s.total
    EvlCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("list/${l.id}") }, bg = if (complete) C.goodSoft else C.surface, border = if (complete) C.good else C.line, pad = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("List")
                    if (complete) {
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(99.dp)).background(C.good), contentAlignment = Alignment.Center) { Bi(Ic.check, 12.dp, C.accentInk) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (s.due > 0) DueBadge("${s.due} due")
                    IconBtn(Ic.copy, { copyWords(ctx, l.words) }, size = 32.dp, iconSize = 18.dp)
                }
            }
            T("${l.id}", 34, bold = true)
            ListBar(s)
            ListLegend(s)
        }
    }
}

@Composable
fun ListsScreen(nav: NavController) {
    val ctx = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("all") }
    var q by rememberSaveable { mutableStateOf("") }
    val query = q.trim().lowercase()
    val gridState = rememberLazyGridState()
    val rev = Store.rev

    // Everything below is cached: it recomputes only when progress, the filter or the query actually changes.
    val allStats = remember(rev) { Words.lists.map { it to Store.listStats(it) } }
    val cards = remember(allStats, filter, query) {
        if (query.isEmpty()) allStats.filter { (_, s) ->
            when (filter) {
                "progress" -> s.read > 0 && s.learnt < s.total
                "new" -> s.read == 0
                "done" -> s.learnt == s.total
                else -> true
            }
        } else emptyList()
    }
    val matches = remember(query) {
        if (query.isNotEmpty()) SEARCH_INDEX.asSequence().filter { it.second.contains(query) }.map { it.first }.take(80).toList() else emptyList()
    }
    val hits = remember(matches, rev) {
        matches.mapIndexed { i, w -> HitRow(w.id, w.word, w.list, Store.level(w.id), if (matches.size == 1) 3 else if (i == 0) 0 else if (i == matches.size - 1) 2 else 1) }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2), state = gridState, modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") { PageHead("Lists", "${Words.lists.size} lists · ${Words.index.size} words") }
        item(key = "search", span = { GridItemSpan(maxLineSpan) }, contentType = "search") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EvlInput(q, { q = it }, "Search", leading = Ic.search, ime = ImeAction.Search)
                ChipRow { FILTERS.forEach { (k, label) -> Chip(label, on = filter == k, onClick = { filter = k }) } }
            }
        }
        if (query.isNotEmpty()) {
            if (hits.isEmpty()) item(key = "nomatch", span = { GridItemSpan(maxLineSpan) }, contentType = "state") { StateView("empty", "No match") }
            else items(hits, key = { "hit-" + it.id }, span = { GridItemSpan(maxLineSpan) }, contentType = { "hit" }) { HitItem(it, nav) }
        } else if (cards.isEmpty()) {
            item(key = "none", span = { GridItemSpan(maxLineSpan) }, contentType = "state") { StateView("empty", "None") }
        } else {
            items(cards, key = { it.first.id }, contentType = { "list" }) { (l, s) -> ListCard(l, s, nav, ctx) }
        }
    }
}
