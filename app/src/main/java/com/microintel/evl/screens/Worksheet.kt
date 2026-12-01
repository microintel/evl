package com.microintel.evl.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import com.microintel.evl.data.Store
import com.microintel.evl.data.Words
import com.microintel.evl.ui.*
import com.microintel.evl.util.WorksheetPdf
import com.microintel.evl.util.WsDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val PER_DAY = listOf(10, 20, 30, 50, 100)
private fun clampI(v: Int, lo: Int, hi: Int) = v.coerceIn(lo, hi)

private fun select(perDay: Int): List<WsDay> {
    val all = Words.all()
    val n = clampI(perDay, 1, 500)
    val max = Math.ceil(all.size / n.toDouble()).toInt()
    val out = ArrayList<WsDay>()
    for (d in 1..max) {
        val ws = all.drop((d - 1) * n).take(n)
        if (ws.isNotEmpty()) out.add(WsDay(d, ws))
    }
    return out
}

@Composable
fun WorksheetScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val total = Words.index.size
    var perDay by remember { mutableIntStateOf(Store.settings.goal) }
    var perDayText by remember { mutableStateOf(Store.settings.goal.toString()) }

    val days = remember(perDay) { select(perDay) }
    val words = days.sumOf { it.words.size }
    val pages = WorksheetPdf.pagesFor(days)
    val tooMany = pages > 1000

    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var ready by remember { mutableStateOf<File?>(null) }
    var fileName by remember { mutableStateOf("") }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = ready
        if (uri != null && f != null) {
            try { ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }; Toasts.show("Saved", "success") }
            catch (_: Exception) { Toasts.show("Failed", "error") }
        }
    }

    fun generate() {
        if (days.isEmpty() || busy) return
        busy = true; progress = 0f; ready = null
        scope.launch {
            try {
                val first = days.first().day; val last = days.last().day
                val name = "EVL-worksheet-day-$first${if (last != first) "-$last" else ""}.pdf"
                val file = File(ctx.cacheDir, "worksheets/$name")
                val duration = minOf(8000L, 4200L + pages * 10L)
                val t0 = System.currentTimeMillis()
                val made = java.util.concurrent.atomic.AtomicBoolean(false)
                val job = launch(Dispatchers.Default) { WorksheetPdf.make(days, 30, file) { }; made.set(true) }
                while (true) {
                    delay(40)
                    val t = minOf(1f, (System.currentTimeMillis() - t0).toFloat() / duration)
                    progress = if (made.get() || t < 0.96f) t else 0.96f
                    if (t >= 1f && made.get()) break
                }
                job.join()
                progress = 1f
                delay(350)
                fileName = name; ready = file
            } catch (_: Exception) { Toasts.show("Failed", "error"); busy = false }
        }
    }

    Page {
        BackLink("Tools") { nav.popBackStack() }
        PageHead("Worksheet", "$total words")
        EvlCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Eyebrow("Words per day")
                EvlInput(perDayText, { t ->
                    perDayText = t.filter { it.isDigit() }.take(3)
                    perDayText.toIntOrNull()?.let { perDay = clampI(it, 1, 500) }
                }, "Words per day", keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                ChipRow { PER_DAY.forEach { n -> Chip("$n", on = perDay == n, onClick = { perDay = n; perDayText = n.toString() }) } }
            }
        }
        Spacer(Modifier.height(12.dp))
        EvlCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Muted(if (words > 0) "${days.size} day${if (days.size > 1) "s" else ""} · $words words · $pages page${if (pages > 1) "s" else ""}" + (if (tooMany) " (too many pages, increase words per day)" else "") else "No words match")
                EvlButton("Download PDF", { generate() }, kind = BtnKind.Primary, wide = true, enabled = words > 0 && !tooMany, icon = Ic.download)
            }
        }
    }

    if (busy) Dialog(onDismissRequest = { if (ready != null) { busy = false; ready = null } }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
            EvlCard(Modifier.padding(24.dp).fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val STEPS = listOf("Collecting words", "Drawing day sheets", "Adding tracker boxes", "Finishing PDF")
                    val st = if (progress < 0.22f) 0 else if (progress < 0.58f) 1 else if (progress < 0.9f) 2 else 3
                    if (ready == null) {
                        T(STEPS[st] + "…", 18, bold = true)
                        BarBase(listOf(progress to C.accent), thick = true)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Muted("Page ${minOf(pages, Math.round(progress * pages))} / $pages", 13); T("${(progress * 100).toInt()}%", 14, bold = true)
                        }
                        STEPS.forEachIndexed { i, s ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(99.dp)).background(if (i < st) C.good else if (i == st) C.accent else C.surface2))
                                T(s, 14, color = if (i <= st) C.text else C.muted)
                            }
                        }
                    } else {
                        BigIcon(Ic.check)
                        T("Worksheet ready", 18, bold = true)
                        EvlButton("Save PDF", { saver.launch(fileName) }, kind = BtnKind.Primary, wide = true, icon = Ic.download)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            EvlButton("Open", {
                                try {
                                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", ready!!)
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                                } catch (_: Exception) { Toasts.show("No PDF app found", "error") }
                            }, Modifier.weight(1f), icon = Ic.open)
                            EvlButton("Share", {
                                try {
                                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", ready!!)
                                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), fileName))
                                } catch (_: Exception) { Toasts.show("Failed", "error") }
                            }, Modifier.weight(1f), icon = Ic.share)
                        }
                        EvlButton("Close", { busy = false; ready = null }, kind = BtnKind.Ghost, wide = true)
                    }
                }
            }
        }
    }
}
