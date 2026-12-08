package com.microintel.evl.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Store
import com.microintel.evl.ui.*

@Composable
fun ReviewScreen(nav: NavController) {
    val rev = Store.rev
    val due = remember(rev) { Store.dueIds().size }
    val up = remember(rev) { Store.upcoming() }
    var mode by rememberSaveable { mutableStateOf("mixed") }
    Page {
        PageHead("Review")
        if (due > 0) {
            EvlCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("$due", 56, bold = true)
                    Muted("due", 15)
                    Seg(listOf("mixed" to "Mixed", "flash" to "Flashcards", "quiz" to "Quiz", "spell" to "Spelling"), mode, { mode = it })
                    EvlButton("Start", { nav.navigate("study/review/$mode") }, kind = BtnKind.Primary, wide = true, icon = Ic.play)
                }
            }
        } else {
            EvlCard(Modifier.fillMaxWidth()) { StateView("success", "Clear", "Lists") { nav.navigate("lists") } }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Tomorrow" to up.tomorrow, "This week" to up.week, "Later" to up.later).forEach { (l, n) ->
                EvlCard(Modifier.weight(1f), pad = 14.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { T("$n", 26, bold = true); Muted(l, 13) }
                }
            }
        }
    }
}

@Composable
fun ToolsScreen(nav: NavController) {
    val rev = Store.rev
    val due = remember(rev) { Store.dueIds().size }
    @Composable fun card(route: String, ic: Int, title: String, sub: String, hot: Boolean = false) {
        EvlCard(Modifier.fillMaxWidth(), onClick = { nav.navigate(route) }, border = if (hot) C.warn else androidx.compose.ui.graphics.Color.Transparent) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ActionIco(ic, hot)
                Column(Modifier.weight(1f)) { T(title, 17, bold = true); Muted(sub) }
                Bi(Ic.chevron, 20.dp, C.muted)
            }
        }
    }
    Page {
        PageHead("Tools")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            card("review", Ic.review, "Review", if (due > 0) "$due due" else "Nothing due", due > 0)
            card("test", Ic.quiz, "Vocabulary test", "How many words you know")
            card("blitz", Ic.flame, "60-second challenge", "Best: ${Rewards.best}")
            card("worksheet", Ic.worksheet, "Worksheet", "Download PDF")
            card("categories", Ic.lists, "Categories", "Words by topic")
        }
    }
}
