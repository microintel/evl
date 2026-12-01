package com.microintel.evl.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.R
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Store
import com.microintel.evl.ui.*
import kotlinx.coroutines.delay
import java.time.LocalTime

private fun greeting(): String {
    val hr = LocalTime.now().hour
    return if (hr < 12) "Good morning" else if (hr < 18) "Good afternoon" else "Good evening"
}

@Composable
private fun StatCard(label: String, value: String, level: String?, modifier: Modifier = Modifier) {
    EvlCard(modifier, pad = 14.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (level != null) StatusDot(level)
            T(value, 26, bold = true)
            Muted(label, 13)
        }
    }
}

@Composable
fun HomeScreen(nav: NavController) {
    val rev = Store.rev                         // refresh when progress changes
    val t = remember(rev) { Store.totals() }
    val due = remember(rev) { Store.dueIds().size }
    val day = Store.today()
    val goal = Store.settings.goal
    val streak = Rewards.streak()
    val frz = Rewards.freezes
    val next = remember(rev) { Store.nextList() }

    LaunchedEffect(Unit) {
        val note = Rewards.takeNotice()
        if (note.isNotEmpty()) { delay(400); Toasts.show(note) }
    }

    Page {
        PageHead(greeting(), null) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
        }

        // hero: today's ring + streak
        val heroShape = RoundedCornerShape(24.dp)
        val heroBg = if (C.dark) Color.Black else C.accent
        val heroFg = if (C.dark) C.text else C.accentInk
        Row(
            Modifier.fillMaxWidth().clip(heroShape).background(heroBg).then(if (C.dark) Modifier.border(1.dp, C.line, heroShape) else Modifier).padding(24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Ring(day.reviewed.toFloat() / goal, 104.dp, 11.dp,
                    track = if (C.dark) Color(0xFF2A2A2A) else Color.White.copy(alpha = 0.28f), fill = if (C.dark) C.accent else C.accentInk)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T("${day.reviewed}", 26, bold = true, color = heroFg)
                    T("of $goal", 12, color = heroFg.copy(alpha = 0.8f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T("TODAY", 12, bold = true, color = heroFg.copy(alpha = 0.75f), letterSpacing = 0.9f)
                T(if (day.reviewed >= goal) "Goal reached" else "${goal - day.reviewed} to go", 24, bold = true, color = heroFg)
                val chipShape = RoundedCornerShape(99.dp)
                Row(
                    Modifier.clip(chipShape).background(if (C.dark) Color.Black else Color.Black.copy(alpha = 0.18f))
                        .then(if (C.dark) Modifier.border(1.dp, C.line, chipShape) else Modifier).padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Bi(Ic.flame, 18.dp, if (streak > 0) Color(0xFFFF7A00) else heroFg)
                    T("$streak", 16, bold = true, color = heroFg)
                    if (frz > 0) {
                        Spacer(Modifier.width(4.dp))
                        Bi(biRes("snow"), 14.dp, heroFg); T("$frz", 14, color = heroFg)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // actions
        if (next != null) {
            val st = Store.listStats(next)
            EvlCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("list/${next.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ActionIco(Ic.cards)
                    Column(Modifier.weight(1f)) {
                        T(if (st.mastered > 0 || st.learning > 0) "Continue List ${next.id}" else "Start List ${next.id}", 17, bold = true)
                        Muted(if (st.new > 0) "${st.new} new words to learn" else "${st.mastered}/${next.words.size} mastered")
                    }
                    Bi(Ic.chevron, 22.dp, C.muted)
                }
            }
        } else {
            EvlCard(Modifier.fillMaxWidth()) { T("All lists complete", 17, bold = true) }
        }
        if (due > 0) {
            Spacer(Modifier.height(10.dp))
            EvlCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("review") }, border = C.warn) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ActionIco(Ic.review, hot = true)
                    Column(Modifier.weight(1f)) {
                        T("$due due for review", 17, bold = true)
                        Muted("Quick refresh keeps words in memory")
                    }
                    Bi(Ic.chevron, 20.dp, C.muted)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // quick tiles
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
        Spacer(Modifier.height(10.dp))
        XpCard()
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Mastered", "${t.mastered}", "mastered", Modifier.weight(1f))
            StatCard("Learning", "${t.learning}", "learning", Modifier.weight(1f))
            StatCard("Not started", "${t.new}", "new", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        EvlCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T("Mastery", 16, bold = true)
                    Muted("${Math.round(t.mastered.toDouble() / t.total * 100)}%")
                }
                SegBar(t.mastered, t.learning, t.total, thick = true)
            }
        }
    }
}
