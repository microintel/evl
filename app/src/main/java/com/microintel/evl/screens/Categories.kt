package com.microintel.evl.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.width
import com.microintel.evl.data.Category
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageBitmap
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import com.microintel.evl.data.memoryImage
import com.microintel.evl.data.wikiImage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.microintel.evl.data.CatProgress
import com.microintel.evl.data.Categories
import com.microintel.evl.data.CategoryItem
import com.microintel.evl.data.loadCategoryItems
import com.microintel.evl.data.Net
import com.microintel.evl.ui.*
import com.microintel.evl.util.Speech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Loaded<T>(val list: List<T>?, val loading: Boolean)

@Composable
fun CategoriesScreen(nav: NavController) {
    val ctx = LocalContext.current.applicationContext
    val words = remember { mutableStateMapOf<String, List<CategoryItem>>() }
    val rev = CatProgress.rev
    OnlineList("Categories", "Tools", { nav.popBackStack() }, { nav.navigate("lists") }, Categories.INDEX, Categories::parseIndex, { it.name }, { it.location },
        right = { IconBtn(Ic.reels, { nav.navigate("catreels") }, size = 48.dp, iconSize = 26.dp, tint = C.accent, bg = C.accentSoft) },
        summary = { cats ->
            LaunchedEffect(cats, Net.changes) { words.putAll(loadCategoryItems(ctx, cats)) }
            val counts = cats.mapNotNull { c -> words[c.location]?.let { CatProgress.count(ctx, c.location, it) } }
            ProgressLine(counts.sumOf { it.first }, counts.sumOf { it.second }, counts.sumOf { it.third })
        }
    ) { _, c ->
        val list = words[c.location]
        val count = remember(rev, list) { list?.let { CatProgress.count(ctx, c.location, it) } }
        CategoryCard(
            c, count,
            onOpen = { nav.navigate("category/${Uri.encode(c.location)}?name=${Uri.encode(c.name)}") },
            onReels = { nav.navigate("catreels?location=${Uri.encode(c.location)}") }
        )
    }
}

/** Large colour card: the category picture, its name and how much is known. */
@Composable
private fun CategoryCard(c: Category, count: Triple<Int, Int, Int>?, onOpen: () -> Unit, onReels: () -> Unit) {
    val art = remember(c.image) { artOf(c.image) }
    val (symbol, fill, bitmap) = art
    // White theme uses the picture's own pale colour; Black theme uses a deep shade of the same hue
    val back = if (fill == null) C.surface else if (!C.dark) fill else {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(fill.toArgb(), hsv)
        Color.hsv(hsv[0], if (hsv[1] < 0.02f) 0f else 0.65f, 0.27f)
    }
    Row(
        Modifier.fillMaxWidth().height(144.dp).clip(RoundedCornerShape(28.dp)).background(back).clickable(onClick = onOpen).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(Modifier.width(92.dp).height(92.dp), contentAlignment = Alignment.Center) {
            if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else if (!symbol.isNullOrEmpty()) T(symbol, 60)
            else Bi(Ic.lists, 52.dp, C.muted)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(c.name, 21, bold = true, maxLines = 2)
            if (count != null) {
                val all = maxOf(1, count.third).toFloat()
                Muted("${count.first} of ${count.third} known", 14)
                BarBase(listOf(count.first / all to C.good, count.second / all to C.warn), false)
            }
        }
        IconBtn(Ic.play, onReels, size = 52.dp, iconSize = 24.dp, tint = C.text, bg = C.bg.copy(alpha = 0.6f))
    }
}

/** A grid card: picture with a number and a corner button, name underneath. */
@Composable
private fun Tile(
    name: String, onClick: () -> Unit, corner: Int?, onCorner: () -> Unit,
    progress: Pair<Float, Float>?, picture: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.surface).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(C.surface2), contentAlignment = Alignment.Center) {
            picture()
            if (corner != null) IconBtn(corner, onCorner, size = 30.dp, iconSize = 15.dp, tint = Color.White, bg = Color(0x99000000),
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp))
        }
        if (progress != null) BarBase(listOf(progress.first to C.good, progress.second to C.warn), false)
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            T(name, 16, bold = true, maxLines = 2, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
        }
    }
}

/** Category pictures come as data: URIs. SVG ones are a colour plus one symbol, so those two are read out. */
private fun artOf(image: String): Triple<String?, Color?, ImageBitmap?> =
        try {
            val bytes = Base64.decode(image.substringAfter("base64,", ""), Base64.DEFAULT)
            if (image.startsWith("data:image/svg")) {
                val svg = String(bytes, Charsets.UTF_8)
                val symbol = Regex("<text[^>]*>([^<]*)</text>").find(svg)?.groupValues?.get(1)?.trim()
                val fill = Regex("<rect[^>]*fill=\"(#[0-9a-fA-F]{6})\"").find(svg)?.groupValues?.get(1)
                Triple(symbol, fill?.let { Color(android.graphics.Color.parseColor(it)) }, null)
            } else Triple(null, null, BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap())
        } catch (_: Exception) { Triple(null, null, null) }

// few downloads at once, so a full screen of tiles stays polite to Wikipedia
@OptIn(ExperimentalCoroutinesApi::class)
private val photoLoader = Dispatchers.IO.limitedParallelism(4)

@Composable
private fun WikiPhoto(url: String, scale: ContentScale) {
    val ctx = LocalContext.current.applicationContext
    val photo by produceState<Pair<Boolean, Bitmap?>>(memoryImage(url).let { (it != null) to it }, url, Net.changes) {
        value = memoryImage(url).let { (it != null) to it }
        if (value.second == null) value = true to withContext(photoLoader) { wikiImage(ctx, url) }
    }
    val bmp = photo.second
    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = scale)
    else Bi(if (photo.first) Ic.inbox else Ic.download, 22.dp, C.muted)
}

@Composable
fun CategoryScreen(nav: NavController, location: String, name: String) {
    val ctx = LocalContext.current
    val rev = CatProgress.rev
    var open by remember { mutableStateOf<CategoryItem?>(null) }
    fun show(item: CategoryItem) { CatProgress.view(ctx, location, item.name); open = item }
    OnlineList(name, "Categories", { nav.popBackStack() }, { nav.navigate("lists") }, location, Categories::parseItems, { it.name }, null,
        right = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconBtn(Ic.quiz, { nav.navigate("catquiz?location=${Uri.encode(location)}") }, size = 48.dp, iconSize = 26.dp, tint = C.accent, bg = C.accentSoft)
                IconBtn(Ic.reels, { nav.navigate("catreels?location=${Uri.encode(location)}") }, size = 48.dp, iconSize = 26.dp, tint = C.accent, bg = C.accentSoft)
            }
        },
        summary = { list ->
            val count = remember(rev, list) { CatProgress.count(ctx, location, list) }
            ProgressLine(count.first, count.second, count.third)
        }
    ) { _, item ->
        val known = remember(rev, item) { item.name in CatProgress.known(ctx, location) }
        Tile(item.name, { show(item) }, corner = if (known) Ic.check else null, onCorner = { show(item) },
            progress = null) { WikiPhoto(item.url, ContentScale.Crop) }
    }

    val item = open ?: return
    val known = remember(rev, item) { item.name in CatProgress.known(ctx, location) }
    fun browse(url: String) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: Exception) { Toasts.show("Couldn't open link", "error") }
    }
    Dialog(onDismissRequest = { open = null }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.surface).verticalScroll(rememberScrollState()).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Zoomable(item.name, Modifier.fillMaxWidth().aspectRatio(1f)) { WikiPhoto(item.url, ContentScale.Fit) }
            T(item.name, 22, bold = true, align = TextAlign.Center)
            EvlButton("Sound", { Speech.speak(item.name, force = true) }, wide = true, icon = Ic.volume)
            EvlButton(if (known) "Known" else "I know it", { CatProgress.setKnown(ctx, location, item.name, !known) },
                wide = true, icon = Ic.check, kind = if (known) BtnKind.Good else BtnKind.Normal)
            EvlButton("Search this on Google", { browse("https://www.google.com/search?q=" + Uri.encode(item.name)) }, wide = true, icon = Ic.search, kind = BtnKind.Ghost)
        }
    }
}

/** (known, viewed, total) over every category saved on this phone. */
@Composable
fun categoryTotals(): Triple<Int, Int, Int> {
    val ctx = LocalContext.current.applicationContext
    val totals by produceState(Triple(0, 0, 0), CatProgress.rev) {
        value = withContext(Dispatchers.IO) {
            val counts = Categories.cached(ctx, Categories.INDEX, Categories::parseIndex).orEmpty().mapNotNull { c ->
                Categories.cached(ctx, c.location, Categories::parseItems)?.let { CatProgress.count(ctx, c.location, it) }
            }
            Triple(counts.sumOf { it.first }, counts.sumOf { it.second }, counts.sumOf { it.third })
        }
    }
    return totals
}

@Composable
fun ProgressLine(known: Int, viewed: Int, total: Int) {
    val all = maxOf(1, total).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BarBase(listOf(known / all to C.good, viewed / all to C.warn), false)
        Muted("$known of $total known", 12)
    }
}

/** Empty and offline states: say what happened, give a way on, and end on something the person can do now. */
@Composable
fun CategoryNotice(searching: Boolean, onMain: () -> Unit, onPractise: () -> Unit, title: String = "Categories not found") {
    val offline = !searching && !Net.online
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BigIcon(if (offline) Ic.wifiOff else Ic.search)
        T(if (offline) "You're offline" else title, 22, bold = true, align = TextAlign.Center)
        Muted(
            if (searching) "Try another word, or see everything again."
            else if (offline) "This will load by itself when you're back."
            else "Nothing to show here yet. Try once more.", 15, align = TextAlign.Center
        )
        EvlButton(if (searching) "Show all" else "Retry", onMain, wide = true, icon = Ic.review)
        EvlButton("Practise word lists", onPractise, wide = true, kind = BtnKind.Primary, icon = Ic.play)
    }
}

/** A searchable, lazily drawn list loaded from the saved copy first, then the network. */
@Composable
private fun <T : Any> OnlineList(
    title: String, backLabel: String, onBack: () -> Unit, onPractise: () -> Unit,
    path: String, parse: (String) -> List<T>, name: (T) -> String, key: ((T) -> String)?,
    right: @Composable () -> Unit, summary: @Composable (List<T>) -> Unit,
    cell: @Composable (Int, T) -> Unit
) {
    val ctx = LocalContext.current.applicationContext
    var attempt by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var wasOffline by remember { mutableStateOf(false) }
    val state by produceState(Loaded<T>(null, true), path, attempt, Net.changes) {
        val saved = withContext(Dispatchers.IO) { Categories.cached(ctx, path, parse) }
        value = Loaded(saved ?: value.list, true)
        val fresh = withContext(Dispatchers.IO) { Categories.fetch(ctx, path, parse) }
        value = Loaded(fresh ?: value.list, false)
        // the high point after a gap: say that everything is back
        if (!Net.online) wasOffline = true
        else if (fresh != null && wasOffline) { wasOffline = false; Toasts.show("Back online. All set", "success") }
    }
    val list = state.list
    val shown = remember(list, query) { if (list == null) emptyList() else Categories.search(list, query, name) }

    LazyVerticalGrid(
        GridCells.Fixed(if (path == Categories.INDEX) 1 else 2),
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                BackLink(backLabel, onBack)
                PageHead(title, if (list != null) "${list.size} ${if (key != null) "categories" else "words"}" else null, right)
                if (list != null) summary(list)
                if (list != null && !Net.online) Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp).background(C.warnSoft, RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Bi(Ic.wifiOff, 16.dp, C.warn)
                    T("Offline. Your saved words are ready.", 13, bold = true)
                }
                if (list != null) EvlInput(query, { query = it }, "Search", leading = Ic.search, ime = androidx.compose.ui.text.input.ImeAction.Search)
            }
        }
        if (list == null) item(span = { GridItemSpan(maxLineSpan) }) {
            if (state.loading) StateView("loading")
            else CategoryNotice(false, { attempt++ }, onPractise)
        } else {
            if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                CategoryNotice(true, { query = "" }, onPractise, if (path == Categories.INDEX) "Categories not found" else "No match")
            }
            itemsIndexed(shown, key = key?.let { k -> { _: Int, v: T -> k(v) } }) { _, v ->
                cell(list.indexOf(v) + 1, v)      // the number stays the same while searching
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.padding(bottom = 16.dp)) {} }
    }
}
