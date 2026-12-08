package com.microintel.evl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.microintel.evl.data.Entry
import com.microintel.evl.data.ListStats
import com.microintel.evl.data.Dictionary
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import kotlinx.coroutines.delay

/* ---------- text ---------- */
@Composable
fun T(
    text: String, size: Int = 16, bold: Boolean = false, color: Color = C.text, modifier: Modifier = Modifier,
    align: TextAlign? = null, italic: Boolean = false, maxLines: Int = Int.MAX_VALUE, weight: FontWeight? = null,
    lineHeight: Int = 0, letterSpacing: Float = 0f, upper: Boolean = false
) {
    Text(
        text = if (upper) text.uppercase() else text, fontSize = size.sp, color = color, modifier = modifier,
        fontWeight = weight ?: if (bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, textAlign = align,
        maxLines = maxLines, overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        lineHeight = if (lineHeight > 0) lineHeight.sp else (size * 1.4f).sp,
        letterSpacing = letterSpacing.sp
    )
}

@Composable fun Muted(text: String, size: Int = 14, modifier: Modifier = Modifier, align: TextAlign? = null) = T(text, size, color = C.muted, modifier = modifier, align = align)

@Composable fun Eyebrow(text: String, modifier: Modifier = Modifier) = T(text, 12, bold = true, color = C.muted, modifier = modifier, upper = true, letterSpacing = 0.9f)

/* ---------- clickable without ripple clutter ---------- */
private val NoRipple = MutableInteractionSource()
fun Modifier.tap(onClick: () -> Unit): Modifier = this.clickable(interactionSource = NoRipple, indication = null, onClick = onClick)

/** Reports the centre of this element in window coordinates (used to anchor "+10 XP"). */
fun Modifier.reportCenter(set: (Offset) -> Unit): Modifier = this.onGloballyPositioned { set(it.boundsInRoot().center) }

/* ---------- cards ---------- */
@Composable
fun EvlCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, bg: Color = C.surface, border: Color = Color.Transparent,
    pad: Dp = 18.dp, content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.clip(shape).background(bg).border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(pad)
    ) { content() }
}

@Composable
fun PageHead(title: String, sub: String? = null, right: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 30, bold = true, letterSpacing = -0.5f)
            if (sub != null) Muted(sub, 15, Modifier.padding(top = 2.dp))
        }
        if (right != null) right()
    }
}

@Composable
fun BackLink(label: String, onClick: () -> Unit) {
    Row(Modifier.tap(onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Bi(Ic.back, 20.dp, C.accent)
        T(label, 16, color = C.accent, weight = FontWeight.SemiBold)
    }
}

/* ---------- buttons ---------- */
enum class BtnKind { Normal, Primary, Good, Bad, Ghost }

@Composable
fun EvlButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.Normal,
    enabled: Boolean = true, icon: Int? = null, selected: Boolean = false, wide: Boolean = false, iconEnd: Int? = null
) {
    val (bg, fg, bd) = when (kind) {
        BtnKind.Primary -> Triple(C.accent, C.accentInk, Color.Transparent)
        BtnKind.Good -> Triple(C.good, C.accentInk, Color.Transparent)
        BtnKind.Bad -> Triple(C.badSoft, C.bad, Color.Transparent)
        BtnKind.Ghost -> Triple(Color.Transparent, C.muted, Color.Transparent)
        else -> Triple(C.surface2, C.text, Color.Transparent)
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier).height(50.dp).alpha(if (enabled) 1f else 0.45f)
            .clip(shape).background(bg).border(if (selected) 2.dp else 1.dp, if (selected) C.accent else bd, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Bi(icon, 18.dp, fg); Spacer(Modifier.width(8.dp)) }
        T(label, 16, color = fg, weight = FontWeight.SemiBold, maxLines = 1)
        if (iconEnd != null) { Spacer(Modifier.width(8.dp)); Bi(iconEnd, 16.dp, fg) }
    }
}

@Composable
fun IconBtn(res: Int, onClick: () -> Unit, size: Dp = 44.dp, iconSize: Dp = 22.dp, tint: Color = C.muted, bg: Color = Color.Transparent, modifier: Modifier = Modifier, bordered: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Bi(res, iconSize, tint) }
}

@Composable
fun Chip(label: String, on: Boolean = false, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier, iconEnd: Int? = null) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier.height(36.dp).clip(shape).background(if (on) C.accent else C.surface2)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(label, 14, color = if (on) C.accentInk else C.text, weight = FontWeight.SemiBold, maxLines = 1)
            if (iconEnd != null) { Spacer(Modifier.width(4.dp)); Bi(iconEnd, 11.dp, C.bad) }
        }
    }
}

@Composable
fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipWrap(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** Segmented control (like .seg). */
@Composable
fun <V> Seg(options: List<Pair<V, String>>, current: V, onPick: (V) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(modifier.clip(shape).background(C.surface2).padding(3.dp)) {
        options.forEach { (v, label) ->
            val on = v == current
            Box(
                Modifier.height(34.dp).clip(RoundedCornerShape(9.dp)).background(if (on) (if (C.dark) C.line else C.bg) else Color.Transparent)
                    .clickable { onPick(v) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) { T(label, 14, color = if (on) C.text else C.muted, weight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

@Composable
fun EvlSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.width(50.dp).height(30.dp).clip(RoundedCornerShape(99.dp)).background(if (checked) C.good else C.surface2)
            .clickable { onChange(!checked) }.padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) { Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White)) }
}

/* ---------- progress ---------- */
@Composable
fun Ring(pct: Float, size: Dp = 104.dp, stroke: Dp = 11.dp, track: Color, fill: Color) {
    Canvas(Modifier.size(size)) {
        val sw = stroke.toPx(); val p = pct.coerceIn(0f, 1f)
        val d = this.size.minDimension - sw
        drawArc(track, 0f, 360f, false, Offset(sw / 2, sw / 2), Size(d, d), style = Stroke(sw))
        drawArc(fill, -90f, 360f * p, false, Offset(sw / 2, sw / 2), Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
    }
}

/** Segmented progress bar: mastered / learning shares of a total. */
@Composable
fun SegBar(mastered: Int, learning: Int, total: Int, thick: Boolean = false, modifier: Modifier = Modifier) {
    val t = if (total > 0) total.toFloat() else 1f
    BarBase(listOf(mastered / t to C.good, learning / t to C.warn), thick, modifier)
}

/** List progress bar: mastered (dark green) / learnt (green) / opened-only (amber). */
@Composable
fun ListBar(st: ListStats, thick: Boolean = false, modifier: Modifier = Modifier) {
    val t = if (st.total > 0) st.total.toFloat() else 1f
    BarBase(listOf(
        st.mastered / t to C.good,
        (st.learnt - st.mastered) / t to mix(C.good, C.surface2, 0.62f),
        (st.read - st.learnt) / t to mix(C.warn, C.surface2, 0.70f)
    ), thick, modifier)
}

@Composable
fun BarBase(parts: List<Pair<Float, Color>>, thick: Boolean, modifier: Modifier = Modifier) {
    val h = if (thick) 10.dp else 6.dp
    Row(modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(99.dp)).background(C.surface2)) {
        parts.forEach { (w, col) -> if (w > 0.0001f) Box(Modifier.weight(w.coerceAtMost(1f)).height(h).background(col)) }
        val rest = 1f - parts.sumOf { it.first.toDouble() }.toFloat()
        if (rest > 0.0001f) Spacer(Modifier.weight(rest))
    }
}

@Composable
fun StatusDot(level: String, size: Dp = 10.dp) {
    val (bg, bd) = when (level) {
        "mastered" -> C.good to C.good
        "learning" -> C.warn to C.warn
        "opened" -> C.warnSoft to C.warn
        "learnt" -> mix(C.good, C.surface2, 0.62f) to C.good
        else -> Color.Transparent to C.line
    }
    // drawn directly: no clip layer per dot, so lists scroll more cheaply
    Box(Modifier.size(size).drawBehind {
        val r = this.size.minDimension / 2
        val line = 2.dp.toPx()
        drawCircle(bg, r)
        drawCircle(bd, r - line / 2, style = Stroke(line))
    })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListLegend(st: ListStats) {
    @Composable fun item(level: String, n: Int, label: String) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
            StatusDot(level, 8.dp); Spacer(Modifier.width(5.dp)); T("$n", 12, bold = true); T(" $label", 12, color = C.muted)
        }
    }
    FlowRow { item("opened", st.read, "opened"); item("learnt", st.learnt, "learnt"); item("mastered", st.mastered, "mastered") }
}

/* ---------- states ---------- */
@Composable
fun StateView(kind: String, label: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (kind) {
            "loading" -> CircularProgressIndicator(Modifier.size(28.dp), color = C.accent, trackColor = C.line, strokeWidth = 3.dp)
            "error" -> Bi(Ic.alert, 30.dp, C.muted)
            "success" -> Bi(Ic.check, 30.dp, C.muted)
            else -> Bi(Ic.inbox, 30.dp, C.muted)
        }
        if (label != null) Muted(label, 16, align = TextAlign.Center)
        if (actionLabel != null && onAction != null) EvlButton(actionLabel, onAction)
    }
}

@Composable
fun BigIcon(res: Int, size: Dp = 80.dp, iconSize: Dp = 40.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(C.goodSoft), contentAlignment = Alignment.Center) {
        Bi(res, iconSize, C.good)
    }
}

/** Flat pulsing placeholder blocks. */
@Composable
fun Skeleton(lines: Int = 3) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val w = listOf(0.4f, 1f, 0.8f, 0.6f)
        for (i in 0 until lines) Box(Modifier.fillMaxWidth(w[i % w.size]).height(14.dp).clip(RoundedCornerShape(7.dp)).background(C.surface2))
    }
}

/** Definitions of an entry (def + example), then extra examples. */
@Composable
fun DefBlock(def: Entry?, count: Int = 2, word: String = "") {
    if (def == null) {
        val off = word.isNotEmpty() && Dictionary.failed(word)
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Bi(if (off) Ic.alert else Ic.inbox, 20.dp, C.muted); Muted(if (off) "Offline" else "No entry", 15)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        def.defs.take(count).forEach { d ->
            Column {
                if (d.pos.isNotEmpty()) Pos(d.pos)
                T(d.def, 16, modifier = Modifier.padding(top = 4.dp))
                if (d.example.isNotEmpty()) T("“${d.example}”", 15, color = C.muted, italic = true, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (def.examples.isNotEmpty()) Column {
            Pos("examples")
            def.examples.forEach { T("“$it”", 15, color = C.muted, italic = true, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

@Composable
fun Pos(text: String) {
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.clip(shape).background(C.accentSoft).padding(horizontal = 8.dp, vertical = 1.dp)) {
        T(text, 12, bold = true, color = C.accent)
    }
}

/** Small amber badge ("3 due"). */
@Composable
fun DueBadge(text: String) {
    Box(Modifier.clip(RoundedCornerShape(99.dp)).background(C.warnSoft).padding(horizontal = 9.dp, vertical = 2.dp)) { T(text, 12, bold = true, color = C.warn) }
}

/* ---------- toast ---------- */
object Toasts {
    var msg by mutableStateOf<String?>(null)
    var kind by mutableStateOf("")
    var stamp by mutableStateOf(0)
    fun show(m: String, k: String = "") { msg = m; kind = k; stamp++ }
}

@Composable
fun ToastHost(modifier: Modifier = Modifier) {
    val m = Toasts.msg
    LaunchedEffect(Toasts.stamp) { if (Toasts.msg != null) { delay(2400); Toasts.msg = null } }
    if (m != null) {
        Row(
            modifier.clip(RoundedCornerShape(14.dp)).background(C.text).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (Toasts.kind.isNotEmpty()) Bi(if (Toasts.kind == "error") Ic.alert else Ic.check, 18.dp, C.bg)
            T(m, 14, color = C.bg, weight = FontWeight.SemiBold)
        }
    }
}

/* ---------- page wrapper ---------- */
@Composable
fun Page(modifier: Modifier = Modifier, bottomSpace: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        content()
        Spacer(Modifier.height(bottomSpace))
    }
}
