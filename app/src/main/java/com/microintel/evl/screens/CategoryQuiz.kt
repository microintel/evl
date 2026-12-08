package com.microintel.evl.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.*
import com.microintel.evl.ui.*
import com.microintel.evl.util.Speech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val QUESTIONS = 10

/** Picture quiz: name what is in the photo, choosing from four words of the same category. */
@Composable
fun CategoryQuizScreen(nav: NavController, location: String) {
    val ctx = LocalContext.current.applicationContext
    var round by remember { mutableIntStateOf(0) }
    val words by produceState<List<CategoryItem>?>(null, location, round) {
        value = null
        value = withContext(Dispatchers.IO) {
            Categories.cached(ctx, location, Categories::parseItems) ?: Categories.fetch(ctx, location, Categories::parseItems)
        }.orEmpty().distinctBy { it.name }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        BackLink("Back") { nav.popBackStack() }
        val list = words
        if (list == null) StateView("loading")
        else if (list.size < 4) StateView("empty", "Not enough words for a quiz", "Retry") { round++ }
        else key(round, list) { Quiz(location, list) { round++ } }
    }
}

@Composable
private fun Quiz(location: String, words: List<CategoryItem>, again: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    // words not yet known come first
    val queue = remember {
        val known = CatProgress.known(ctx, location)
        words.filter { it.url.isNotEmpty() }.shuffled().sortedBy { it.name in known }
    }
    var pos by remember { mutableIntStateOf(0) }
    var asked by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var run by remember { mutableIntStateOf(0) }
    var bestRun by remember { mutableIntStateOf(0) }

    val item = queue.getOrNull(pos)
    if (item == null || asked >= QUESTIONS) {
        Result(score, asked, bestRun, again)
        return
    }
    key(pos) {
        var picked by remember { mutableStateOf<String?>(null) }
        val options = remember { (words.map { it.name }.filter { it != item.name }.shuffled().take(3) + item.name).shuffled() }
        val photo by produceState<Bitmap?>(memoryImage(item.url)) {
            if (value == null) value = withContext(Dispatchers.IO) { wikiImage(ctx, item.url) }
            if (value == null) pos++          // no photo: use another word
        }
        fun next() { asked++; pos++ }
        LaunchedEffect(picked) { if (picked == item.name) { delay(900); next() } }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Muted("Question ${asked + 1} · Score $score", 14)
            Box(Modifier.fillMaxWidth().aspectRatio(1.2f).clip(RoundedCornerShape(20.dp)).background(C.surface), contentAlignment = Alignment.Center) {
                val bmp = photo
                if (bmp == null) StateView("loading")
                else Image(bmp.asImageBitmap(), "Quiz picture", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            if (photo != null) options.forEach { option ->
                val back = if (picked != null && option == item.name) C.goodSoft else if (picked == option) C.badSoft else C.surface
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(back).clickable(enabled = picked == null) {
                        picked = option
                        val right = option == item.name
                        if (right) { score++; run++; bestRun = maxOf(bestRun, run) } else run = 0
                        if (right) CatProgress.setKnown(ctx, location, item.name, true) else CatProgress.view(ctx, location, item.name)
                        Speech.speak(item.name)
                    }.padding(16.dp)
                ) { T(option, 17, bold = true) }
            }
            if (picked != null && picked != item.name) EvlButton("Next", { next() }, wide = true, kind = BtnKind.Primary, iconEnd = Ic.chevron)
        }
    }
}

/** Ends on the high point: the score and the longest run of right answers. */
@Composable
private fun Result(score: Int, asked: Int, bestRun: Int, again: () -> Unit) {
    if (asked == 0) {
        StateView("empty", "No photos available", "Retry", again)
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BigIcon(biRes("trophy"))
        T("$score of $asked", 34, bold = true)
        Muted(if (bestRun > 1) "Best run: $bestRun in a row. Well done!" else "Every try helps you remember.", 15, align = TextAlign.Center)
        EvlButton("Play again", again, wide = true, kind = BtnKind.Primary, icon = Ic.review)
    }
}
