package com.microintel.evl.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Which category words were viewed / marked known. */
object CatProgress {
    var rev by mutableIntStateOf(0); private set
    private fun prefs(c: Context) = c.getSharedPreferences("category_progress", Context.MODE_PRIVATE)
    fun seen(c: Context, loc: String): Set<String> = prefs(c).getStringSet("seen:$loc", null) ?: emptySet()
    fun known(c: Context, loc: String): Set<String> = prefs(c).getStringSet("known:$loc", null) ?: emptySet()

    private fun put(c: Context, key: String, name: String, on: Boolean) {
        val set = HashSet(prefs(c).getStringSet(key, null) ?: emptySet())
        if (if (on) set.add(name) else set.remove(name)) { prefs(c).edit().putStringSet(key, set).apply(); rev++ }
    }
    fun view(c: Context, loc: String, name: String) = put(c, "seen:$loc", name, true)
    fun setKnown(c: Context, loc: String, name: String, on: Boolean) {
        if (on) view(c, loc, name)
        put(c, "known:$loc", name, on)
    }

    /** (known, viewed but not known, total) for one category. */
    fun count(c: Context, loc: String, items: List<CategoryItem>): Triple<Int, Int, Int> {
        val names = items.mapTo(HashSet()) { it.name }
        val k = known(c, loc); val s = seen(c, loc)
        val known = names.count { it in k }
        return Triple(known, names.count { it in s && it !in k }, names.size)
    }
}

/** Words of many categories: saved copies first, only missing ones downloaded, 6 at a time. */
suspend fun loadCategoryItems(ctx: Context, cats: List<Category>): Map<String, List<CategoryItem>> = coroutineScope {
    val gate = Semaphore(6)
    cats.map { cat ->
        async(Dispatchers.IO) {
            gate.withPermit {
                val list = Categories.cached(ctx, cat.location, Categories::parseItems)
                    ?: if (Net.online) Categories.fetch(ctx, cat.location, Categories::parseItems) else null
                list?.let { cat.location to it }
            }
        }
    }.awaitAll().filterNotNull().toMap()
}

// recently shown photos stay in memory (up to 1/8 of the app's heap), so swiping back is instant
private val memory = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8192).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
}

fun memoryImage(page: String): Bitmap? = memory.get(page)

/** The lead photo of an item's Wikipedia page: memory, then phone storage, then network. Blocking. */
fun wikiImage(ctx: Context, page: String): Bitmap? = memory.get(page) ?: try {
    val uri = Uri.parse(page)
    val host = uri.host.orEmpty()
    val title = page.substringAfter("/wiki/", "").substringBefore('#').substringBefore('?')
    if (!host.endsWith(".wikipedia.org") || title.isEmpty()) null else {
        val id = MessageDigest.getInstance("MD5").digest(page.toByteArray()).joinToString("") { "%02x".format(it) }
        val file = File(File(ctx.filesDir, "wikiimg").apply { mkdirs() }, id)
        val none = File(file.path + ".none")          // pages known to have no photo are not asked again
        if (!file.exists() && !none.exists()) {
            val r = Net.get("https://$host/api/rest_v1/page/summary/${Uri.encode(Uri.decode(title))}")
            val src = if (r.code in 200..299) JSONObject(r.body).optJSONObject("thumbnail")?.optString("source").orEmpty() else ""
            if (r.code == 404 || (r.code in 200..299 && src.isEmpty())) none.createNewFile()
            if (src.startsWith("https://")) {
                val c = URL(src).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 8000; c.readTimeout = 8000
                    c.setRequestProperty("User-Agent", "EVL-Android/1.0 (Microintel)")
                    if (c.responseCode !in 200..299) throw java.io.IOException("image " + c.responseCode)
                    val bytes = c.inputStream.use { it.readBytes() }
                    val tmp = File(file.path + ".tmp"); tmp.writeBytes(bytes); tmp.renameTo(file)
                } finally { c.disconnect() }
            }
        }
        val bmp = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
        if (bmp != null) memory.put(page, bmp) else if (file.exists()) file.delete()   // damaged file: fetch again next time
        bmp
    }
} catch (_: Exception) { null }
