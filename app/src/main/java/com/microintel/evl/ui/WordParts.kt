package com.microintel.evl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.microintel.evl.data.Dictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/* ======================= word family bottom sheet ======================= */

object FamilyUi {
    var word by mutableStateOf<String?>(null)
    var openId by mutableIntStateOf(0)
    fun open(w: String) { word = w; openId++ }
}

/** The family icon button used in lists, reels and cards. */
@Composable
fun FamilyButton(word: String, size: Dp = 44.dp, iconSize: Dp = 20.dp, tint: Color = C.muted, bg: Color = Color.Transparent, bordered: Boolean = false) {
    IconBtn(Ic.family, { FamilyUi.open(word) }, size = size, iconSize = iconSize, tint = tint, bg = bg, bordered = bordered)
}

private class Fam(
    val ipa: String, val syl: Int, val poss: List<String>, val of: String, val verb: Map<String, String>?, val plain: Map<String, String>,
    val syn: List<String>, val ant: List<String>, val fam: Map<String, List<String>>, val known: Set<String>
)

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun loadFam(w: String): Fam? {
    val d = Dictionary.raw(w) ?: return null
    val ms = d.optJSONArray("meanings")
    val names = mapOf("noun" to "noun", "verb" to "verb", "adj" to "adjective", "adv" to "adverb")
    val poss = if (ms == null) emptyList() else (0 until ms.length()).map { ms.getJSONObject(it).optString("pos") }.map { names[it] ?: it }.distinct()
    val forms: JSONObject? = d.optJSONObject("forms")
    val v = forms?.optJSONObject("verb")
    val verb = v?.let { mapOf("third" to it.optString("third"), "ing" to it.optString("ing"), "past" to it.optString("past"), "pp" to it.optString("pp")) }
    val plain = mapOf("plural" to (forms?.optString("plural") ?: ""), "comp" to (forms?.optString("comp") ?: ""), "sup" to (forms?.optString("sup") ?: ""))
    val syn = d.optJSONArray("syn").strings(); val ant = d.optJSONArray("ant").strings()
    val famObj = d.optJSONObject("fam")
    val fam = HashMap<String, List<String>>()
    for (p in listOf("n", "v", "adj", "adv")) fam[p] = famObj?.optJSONArray(p).strings()
    val known = (syn + ant + fam.values.flatten()).filter { Dictionary.raw(it) != null }.toSet()
    return Fam(d.optString("ipa"), d.optInt("syl"), poss, d.optString("of"), verb, plain, syn, ant, fam, known)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FamilyHost() {
    val w0 = FamilyUi.word ?: return
    key(FamilyUi.openId) {
        val stack = remember { mutableStateListOf<String>() }
        var shown by remember { mutableStateOf(w0.lowercase().trim()) }
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val fam by produceState<Pair<String, Fam?>?>(null, shown) {
            value = null
            value = shown to withContext(Dispatchers.IO) { loadFam(shown) }
        }
        fun show(w: String) { stack.add(shown); shown = w.lowercase().trim() }

        ModalBottomSheet(onDismissRequest = { FamilyUi.word = null }, sheetState = sheet, containerColor = C.bg, contentColor = C.text) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (stack.isNotEmpty()) IconBtn(Ic.back, { shown = stack.removeAt(stack.size - 1) }, iconSize = 22.dp)
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Word family")
                        T(shown, 26, bold = true)
                    }
                    IconBtn(Ic.x, { FamilyUi.word = null })
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val cur = fam
                    if (cur == null || cur.first != shown) StateView("loading")
                    else if (cur.second == null) StateView("empty", "No word family data for this word")
                    else {
                        val d = cur.second!!
                        // summary
                        val meta = ArrayList<String>()
                        meta.add(d.poss.joinToString(" / "))
                        if (d.syl > 0) meta.add(d.syl.toString() + if (d.syl == 1) " syllable" else " syllables")
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (d.ipa.isNotEmpty()) T(d.ipa, 20, color = C.accent)
                            Muted(meta.filter { it.isNotEmpty() }.joinToString(" · "), 14)
                            if (d.of.isNotEmpty()) Muted("Form of ${d.of}", 14)
                        }
                        // forms
                        val v = d.verb
                        val forms = if (v != null) listOf("Base" to shown, "He / she / it" to v["third"], "-ing" to v["ing"], "Past" to v["past"], "Past participle" to v["pp"])
                        else listOf("Plural" to d.plain["plural"], "Comparative" to d.plain["comp"], "Superlative" to d.plain["sup"])
                        val fl = forms.filter { !it.second.isNullOrEmpty() }
                        if (fl.isNotEmpty()) Section(if (v != null) "Verb forms" else "Forms") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                fl.forEach { (k, value) ->
                                    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(C.surface2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Muted(k, 12); T(value!!, 16, bold = true)
                                    }
                                }
                            }
                        }
                        if (d.syn.isNotEmpty()) Section("Synonyms") { FamChips(d.syn, d.known, false) { show(it) } }
                        if (d.ant.isNotEmpty()) Section("Opposites") { FamChips(d.ant, d.known, true) { show(it) } }
                        val labels = listOf("n" to "Nouns", "v" to "Verbs", "adj" to "Adjectives", "adv" to "Adverbs")
                        val groups = labels.filter { (d.fam[it.first] ?: emptyList()).isNotEmpty() }
                        Section("Word family") {
                            if (groups.isEmpty()) Muted("No related words listed in the dictionary.", 15)
                            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { (p, label) -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Muted(label, 12); FamChips(d.fam[p]!!, d.known, false) { show(it) } } }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun Section(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { T(label, 15, bold = true); content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FamChips(words: List<String>, known: Set<String>, opp: Boolean, onTap: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        words.forEach { w ->
            val shape = RoundedCornerShape(99.dp)
            val ok = known.contains(w)
            Box(
                Modifier.height(36.dp).clip(shape).background(if (opp) C.badSoft else if (C.dark) Color.Black else C.surface).border(1.dp, if (opp) C.bad else C.line, shape)
                    .then(if (ok) Modifier.clickable { onTap(w) } else Modifier).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { T(w, 14, color = if (opp) C.bad else if (ok) C.accent else C.text, weight = FontWeight.SemiBold) }
        }
    }
}
