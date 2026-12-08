package com.microintel.evl.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate as rotateScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.microintel.evl.data.BannerData
import com.microintel.evl.data.Fx
import com.microintel.evl.data.Net
import com.microintel.evl.data.Rewards
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

/** Draws all reward feedback on top of the app: banners, +XP floats, combo / lucky pills, flash, confetti, chest. */
@Composable
fun FxHost() {
    FlashOverlay()
    ConfettiLayer()
    ComboPills()
    FloatsLayer()
    BannerLayer()
    NetPill()
    if (Fx.chestOpen) ChestDialog()
}

/* ---------- banners ---------- */
@Composable
private fun BannerLayer() {
    val b = Fx.banners.firstOrNull() ?: return
    key(b) {
        LaunchedEffect(b) { delay(b.ms); Fx.banners.remove(b) }
        val low = Fx.popupsLow
        val place = if (low) Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(bottom = 168.dp)
        else Modifier.fillMaxSize().statusBarsPadding().padding(top = 14.dp)
        Box(place, contentAlignment = if (low) Alignment.BottomCenter else Alignment.TopCenter) {
            AnimatedVisibility(visible = true, enter = slideInVertically(tween(300)) { if (low) it * 2 else -it * 2 } + fadeIn(tween(200))) {
                BannerCard(b)
            }
        }
    }
}

@Composable
private fun BannerCard(b: BannerData) {
    Row(
        Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).background(C.text).padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Bi(biRes(b.icon), 30.dp, Color(0xFFFBBF24))
        Column {
            T(b.title, 16, bold = true, color = C.bg)
            if (b.sub != null) T(b.sub, 13, color = C.bg.copy(alpha = 0.75f))
        }
    }
}

/* ---------- +10 XP floats ---------- */
@Composable
private fun FloatsLayer() {
    val cfg = LocalConfiguration.current
    val dens = LocalDensity.current
    Fx.floats.toList().forEach { f ->
        key(f.id) {
            val p = remember { Animatable(0f) }
            LaunchedEffect(Unit) { p.animateTo(1f, tween(1200, easing = LinearEasing)) }
            val startX = f.at?.x ?: (cfg.screenWidthDp * dens.density / 2f)
            val startY = f.at?.y ?: (cfg.screenHeightDp * dens.density * 0.38f)
            Row(
                Modifier.offset { IntOffset((startX - 60.dp.toPx()).toInt(), (startY - 70.dp.toPx() * p.value).toInt()) }
                    .width(120.dp).alpha((1f - p.value * p.value).coerceIn(0f, 1f)),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                T(f.text, 22, bold = true, color = Color(0xFF16A34A))
                if (f.icon != null) { Spacer(Modifier.width(4.dp)); Bi(biRes(f.icon), 22.dp, Color(0xFF16A34A)) }
            }
        }
    }
}

/* ---------- combo + lucky pills ---------- */
@Composable
private fun ComboPills() {
    val combo = Fx.combo
    val scale = remember { Animatable(1f) }
    LaunchedEffect(Fx.comboPop) { if (Fx.comboPop > 0) { scale.snapTo(1.45f); scale.animateTo(1f, tween(260)) } }
    val low = Fx.popupsLow
    val place = if (low) Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(bottom = 80.dp)
    else Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)
    Column(place, verticalArrangement = if (low) Arrangement.Bottom else Arrangement.Top, horizontalAlignment = Alignment.CenterHorizontally) {
        if (combo >= 3) {
            Row(
                Modifier.scale(scale.value).clip(RoundedCornerShape(99.dp)).background(Color(0xFFFF7A00)).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) { Bi(biRes("fire"), 20.dp, Color.White); T("x$combo", 18, bold = true, color = Color.White, weight = FontWeight.ExtraBold) }
        }
        if (Fx.lucky) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xFF16A34A)).padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) { Bi(biRes("clover"), 16.dp, Color.White); T("Lucky word: 2x XP!", 14, color = Color.White, weight = FontWeight.Bold) }
        }
    }
}

/* ---------- green pulse / red pulse ---------- */
@Composable
private fun FlashOverlay() {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Fx.flashTick) {
        if (Fx.flashTick > 0) { a.snapTo(0f); a.animateTo(1f, tween(130)); a.animateTo(0f, tween(390)) }
    }
    if (a.value > 0.001f) {
        val col = if (Fx.flashOk) Color(0xFF22C55E) else Color(0xFFEF4444)
        Canvas(Modifier.fillMaxSize()) {
            val r = max(size.width, size.height) * 0.75f
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Transparent, col.copy(alpha = 0.55f * a.value)), center = Offset(size.width / 2, size.height / 2), radius = r))
        }
    }
}

/* ---------- confetti ---------- */
private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, val s: Float, val c: Color, var r: Float, val vr: Float)

private val CONFETTI = listOf(0xFF3B5BFD, 0xFF22C55E, 0xFFF59E0B, 0xFFEF4444, 0xFFA855F7, 0xFF06B6D4, 0xFFEC4899).map { Color(it) }

@Composable
private fun ConfettiLayer() {
    val parts = remember { ArrayList<Particle>() }
    var frame by remember { mutableIntStateOf(0) }
    val d = LocalDensity.current.density
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp * d
    val h = cfg.screenHeightDp * d
    val req = Fx.confetti
    LaunchedEffect(req) {
        if (req == null) return@LaunchedEffect
        repeat(req.n) {
            parts.add(Particle(
                w / 2 + Random.nextInt(-60, 61) * d, h * 0.4f, (Random.nextFloat() - 0.5f) * 14f * d, -Random.nextInt(5, 16) * d,
                Random.nextInt(6, 12) * d, CONFETTI[Random.nextInt(CONFETTI.size)], Random.nextFloat() * 6f, (Random.nextFloat() - 0.5f) * 0.4f
            ))
        }
        var last = 0L
        while (parts.isNotEmpty()) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            val k = if (last == 0L) 1f else ((now - last) / 16_666_667f).coerceIn(0.2f, 3f)
            last = now
            parts.removeAll { it.y > h + 30 * d }
            for (p in parts) {
                p.vy += 0.38f * d * k; p.vx *= 0.99f.pow(k); p.x += p.vx * k; p.y += p.vy * k; p.r += p.vr * k
            }
            frame++
        }
        frame++
    }
    if (parts.isNotEmpty()) {
        Canvas(Modifier.fillMaxSize()) {
            val tick = frame
            if (tick < 0) return@Canvas
            for (p in parts) {
                rotateScope((p.r * 180f / PI.toFloat()), Offset(p.x, p.y)) {
                    drawRect(p.c, Offset(p.x - p.s / 2, p.y - p.s / 3), Size(p.s, p.s * 0.6f))
                }
            }
        }
    }
}

/* ---------- daily mystery chest ---------- */
@Composable
private fun ChestDialog() {
    var opened by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val rot = remember { Animatable(0f) }
    LaunchedEffect(opened) {
        if (opened) {
            for (x in listOf(-14f, 14f, -10f, 10f, -5f, 0f)) rot.animateTo(x, tween(100))
            Rewards.confetti(140)
        }
    }
    Dialog(onDismissRequest = { Fx.chestOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.padding(24.dp).clip(RoundedCornerShape(24.dp)).background(C.surface).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.rotate(rot.value).tap { if (!opened) { text = Rewards.rollChest(); opened = true } }.padding(8.dp)) {
                    Bi(if (opened) biRes("stars") else biRes("gift"), 92.dp, C.accent)
                }
                T(if (opened) text else "Daily mystery chest", 22, bold = true, align = TextAlign.Center)
                Muted(if (opened) "Come back tomorrow for another" else "Tap the chest to open it", 15, align = TextAlign.Center)
                if (opened) EvlButton("Nice!", { Fx.chestOpen = false }, kind = BtnKind.Primary, wide = true)
                else EvlButton("Later", { Fx.chestOpen = false }, kind = BtnKind.Ghost, wide = true)
            }
        }
    }
}

/* ---------- online / offline pill ---------- */
@Composable
private fun NetPill() {
    var showBack by remember { mutableStateOf(false) }
    LaunchedEffect(Net.changes) {
        if (Net.changes > 0 && Net.online) { showBack = true; delay(2600); showBack = false }
    }
    val off = !Net.online
    if (off || showBack) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(if (off) C.warnSoft else C.goodSoft).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(99.dp)).background(if (off) C.warn else C.good))
                T(if (off) "Offline · progress still saves" else "Back online", 13, bold = true, color = if (off) C.warn else C.good)
            }
        }
    }
}
