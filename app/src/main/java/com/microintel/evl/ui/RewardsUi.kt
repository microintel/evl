package com.microintel.evl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.microintel.evl.data.Rewards
import kotlinx.coroutines.delay

/** Level / XP card (rw-xp). */
@Composable
fun XpCard(modifier: Modifier = Modifier) {
    val l = Rewards.level()
    EvlCard(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                T("Lv ${l.i + 1} · ${l.name}", 16, bold = true)
                Muted(if (l.max) "${Rewards.xp} XP · max level" else "${Rewards.xp} / ${l.next} XP")
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(C.surface2)) {
                Box(Modifier.fillMaxWidth(l.pct.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(99.dp)).background(C.accent))
            }
        }
    }
}

/** Small XP pill shown in the study header. */
@Composable
fun XpChip() {
    Box(Modifier.clip(RoundedCornerShape(99.dp)).background(if (C.dark) Color.Black else C.accentSoft).border(1.dp, if (C.dark) C.line else Color.Transparent, RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        T("${Rewards.xp} XP", 12, bold = true, color = C.accent)
    }
}

@Composable
fun BadgesShelf() {
    EvlCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Badges", 16, bold = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Rewards.BADGES.forEach { b ->
                    val on = Rewards.badges.containsKey(b.id)
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.weight(1f).alpha(if (on) 1f else 0.45f).clip(shape).background(if (on) C.accentSoft else Color.Transparent)
                            .border(1.dp, if (on) C.accent else C.line, shape).padding(horizontal = 6.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Bi(biRes(b.icon), 30.dp, if (on) (if (b.icon == "fire") Color(0xFFFF7A00) else C.accent) else C.muted)
                        T(b.name, 13, bold = true, align = TextAlign.Center)
                        Muted(if (on) "Unlocked" else b.hint, 11, align = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** 1-3 stars that pop in one after another. */
@Composable
fun StarsRow(acc: Int) {
    val n = Rewards.stars(acc)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        for (i in 1..3) {
            val sc = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(250L + i * 280L); sc.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            Box(Modifier.padding(horizontal = 4.dp).scale(sc.value)) {
                Bi(biRes("star"), 54.dp, if (i <= n) Color(0xFFFBBF24) else C.line)
            }
        }
    }
}

/** Mystery chest card / tile (home screen). */
@Composable
fun ChestCard(tile: Boolean, modifier: Modifier = Modifier) {
    val s = Rewards.chestState()
    val ready = s == "ready"
    val ico = biRes(if (s == "opened") "check" else if (ready) "gift" else "lock")
    val onClick = { if (ready) Rewards.openChest() }
    EvlCard(modifier, onClick = onClick, border = if (ready) C.warn else C.line, pad = if (tile) 14.dp else 18.dp) {
        if (tile) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionIco(ico, ready)
                T("Chest", 16, bold = true)
                Muted(if (ready) "Open it!" else if (s == "opened") "Opened" else "Locked", 13)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ActionIco(ico, ready)
                Column(Modifier.weight(1f)) {
                    T(if (ready) "Open your chest" else "Mystery chest", 17, bold = true)
                    Muted(if (ready) "Tap to open" else if (s == "opened") "Opened today" else "Opens after your first session")
                }
            }
        }
    }
}

/** Rounded square icon holder used by action cards. */
@Composable
fun ActionIco(res: Int, hot: Boolean = false, size: Int = 50) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.size(size.dp).clip(shape).background(if (C.dark) Color.Black else if (hot) C.warnSoft else C.accentSoft)
            .then(if (C.dark) Modifier.border(1.dp, if (hot) C.warn else C.line, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) { Bi(res, (size * 0.5f).dp, if (hot) C.warn else C.accent) }
}
