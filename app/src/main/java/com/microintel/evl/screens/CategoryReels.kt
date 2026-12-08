package com.microintel.evl.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.*
import com.microintel.evl.ui.*
import com.microintel.evl.util.Speech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// one background per reel, repeating: soft shades for the White theme, deep ones for Black
private val LIGHT_BACKS = listOf(0xFFFFE3E3, 0xFFFFEFD6, 0xFFFFF8C9, 0xFFE0F5DD, 0xFFD9F3F3, 0xFFDFE9FF, 0xFFEDE2FF, 0xFFFCE1F1).map { Color(it) }
private val DARK_BACKS = listOf(0xFF3A1418, 0xFF3A2410, 0xFF33300C, 0xFF122E17, 0xFF0C2F31, 0xFF111F3D, 0xFF24163D, 0xFF37132B).map { Color(it) }

private class Reel(val category: Category, val item: CategoryItem)

/** Swipeable photo cards. location = "" plays every category. */
@Composable
fun CategoryReelsScreen(nav: NavController, location: String) {
    val ctx = LocalContext.current.applicationContext
    var attempt by remember { mutableIntStateOf(0) }
    val reels by produceState<List<Reel>?>(null, location, attempt) {
        value = null
        val cats = withContext(Dispatchers.IO) {
            Categories.cached(ctx, Categories.INDEX, Categories::parseIndex)
                ?: Categories.fetch(ctx, Categories.INDEX, Categories::parseIndex)
        }.orEmpty()
        val wanted = if (location.isEmpty()) cats else cats.filter { it.location == location }
        val items = loadCategoryItems(ctx, wanted)
        var all = wanted.flatMap { c -> items[c.location].orEmpty().map { Reel(c, it) } }
        if (location.isEmpty()) all = all.shuffled()
        // new words first, then viewed ones, known ones last
        value = all.sortedBy {
            val name = it.item.name
            if (name in CatProgress.known(ctx, it.category.location)) 2
            else if (name in CatProgress.seen(ctx, it.category.location)) 1 else 0
        }
    }
    // internet back: reload only if nothing is showing, so a playing reel never jumps
    LaunchedEffect(Net.changes) { if (Net.online && reels?.isEmpty() == true) attempt++ }
    DisposableEffect(Unit) { onDispose { Speech.stop() } }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        BackLink("Back") { nav.popBackStack() }
        val list = reels
        if (list == null) StateView("loading")
        else if (list.isEmpty()) CategoryNotice(false, { attempt++ }, { nav.navigate("lists") })
        else {
            val pager = rememberPagerState { list.size }
            // save the next few photos ahead of the swipe
            LaunchedEffect(list, pager.settledPage, Net.changes) {
                withContext(Dispatchers.IO) {
                    for (next in list.drop(pager.settledPage + 1).take(4)) {
                        ensureActive()
                        wikiImage(ctx, next.item.url)
                    }
                }
            }
            LaunchedEffect(list) {
                snapshotFlow { pager.settledPage }.collect { i ->
                    list.getOrNull(i)?.let {
                        CatProgress.view(ctx, it.category.location, it.item.name)
                        Speech.speak(it.item.name)
                    }
                }
            }
            VerticalPager(
                pager, Modifier.weight(1f), beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.15f)
            ) { i ->
                val backs = if (C.dark) DARK_BACKS else LIGHT_BACKS
                ReelCard(list[i], backs[i % backs.size])
            }
        }
    }
}

@Composable
private fun ReelCard(reel: Reel, back: Color) {
    val ctx = LocalContext.current.applicationContext
    val photo by produceState<Pair<Boolean, Bitmap?>>(memoryImage(reel.item.url).let { (it != null) to it }, reel.item.url, Net.changes) {
        value = true to withContext(Dispatchers.IO) { wikiImage(ctx, reel.item.url) }
    }
    val rev = CatProgress.rev
    val known = remember(rev, reel) { reel.item.name in CatProgress.known(ctx, reel.category.location) }
    Column(
        Modifier.fillMaxSize().padding(vertical = 8.dp).clip(RoundedCornerShape(28.dp)).background(back).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Zoomable(reel.item.url + reel.item.name, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp))) {
            val bmp = photo.second
            if (bmp != null) Image(bmp.asImageBitmap(), reel.item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else if (!photo.first) StateView("loading")
            else StateView("empty", "No photo")
        }
        Muted(reel.category.name, 14)
        T(reel.item.name, 32, bold = true)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EvlButton("Sound", { Speech.speak(reel.item.name, force = true) }, icon = Ic.volume)
            EvlButton(
                if (known) "Known" else "I know it", { CatProgress.setKnown(ctx, reel.category.location, reel.item.name, !known) },
                kind = if (known) BtnKind.Good else BtnKind.Normal, icon = Ic.check
            )
        }
    }
}
