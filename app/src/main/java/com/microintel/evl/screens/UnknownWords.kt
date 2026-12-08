package com.microintel.evl.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.microintel.evl.ui.*

private const val PREVIEW = 30

/** Words answered "don't know" in the vocabulary test, with copy and text-file download. */
@Composable
fun UnknownWords(words: List<String>) {
    if (words.isEmpty()) return
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var all by rememberSaveable { mutableStateOf(false) }
    val text = words.joinToString("\n")      // one word per line

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            Toasts.show("Saved", "success")
        } catch (_: Exception) { Toasts.show("Failed", "error") }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Unknown words (${words.size})", 15, bold = true)
        Muted((if (all) words else words.take(PREVIEW)).joinToString(", "), 14)
        if (words.size > PREVIEW) EvlButton(if (all) "Show less" else "Show all", { all = !all }, wide = true, kind = BtnKind.Ghost)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EvlButton("Copy", { clipboard.setText(AnnotatedString(text)); Toasts.show("Copied", "success") }, Modifier.weight(1f), icon = Ic.copy)
            EvlButton("Download", { saver.launch("unknown-words.txt") }, Modifier.weight(1f), icon = Ic.download)
        }
    }
}
