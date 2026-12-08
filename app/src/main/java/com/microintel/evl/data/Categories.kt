package com.microintel.evl.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File

class Category(val name: String, val location: String, val image: String = "")
class CategoryItem(val name: String, val url: String)

/**
 * Online word categories from the Mitra site. Nothing is hard-coded except the address.
 * Strategy: show the saved copy at once, then refresh it from the network (stale-while-revalidate),
 * so a category opened once also works offline.
 */
object Categories {
    // GitHub Pages first, the repository's raw files as a backup
    private val BASES = listOf(
        "https://microintel.github.io/mitra/categories/",
        "https://raw.githubusercontent.com/microintel/mitra/main/categories/"
    )
    const val INDEX = "categories.json"

    private fun file(ctx: Context, path: String) = File(File(ctx.filesDir, "categories"), path.replace('/', '_'))

    /** Blocking; call on a background dispatcher. */
    fun <T> cached(ctx: Context, path: String, parse: (String) -> List<T>): List<T>? =
        try { parse(file(ctx, path).readText()).ifEmpty { null } } catch (_: Exception) { null }

    /** Blocking. Returns null when no address gives usable data; a good reply replaces the saved copy. */
    fun <T> fetch(ctx: Context, path: String, parse: (String) -> List<T>): List<T>? {
        for (base in BASES) {
            try {
                val r = Net.get(base + path.replace(" ", "%20"))
                if (r.code !in 200..299) continue
                val list = parse(r.body)
                if (list.isEmpty()) continue
                try {
                    val f = file(ctx, path)
                    f.parentFile?.mkdirs()
                    val tmp = File(f.path + ".tmp")
                    tmp.writeText(r.body)
                    tmp.renameTo(f)
                } catch (_: Exception) { /* saving is optional */ }
                return list
            } catch (_: Exception) { /* try the next address */ }
        }
        return null
    }

    fun parseIndex(json: String): List<Category> {
        val a = JSONArray(json.removePrefix("\uFEFF"))
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim()
            val loc = o.optString("location").trim()
            // only relative files inside the categories folder
            if (name.isEmpty() || !loc.endsWith(".json") || loc.contains("..") || loc.contains("://")) null
            else Category(name, loc, o.optString("image"))
        }.distinctBy { it.location }
    }

    fun parseItems(json: String): List<CategoryItem> {
        val root = JSONTokener(json.removePrefix("\uFEFF")).nextValue()
        val a = root as? JSONArray ?: (root as? JSONObject)?.optJSONArray("data") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i)
            val name = (o?.optString("name") ?: a.optString(i)).trim()
            if (name.isEmpty()) null else CategoryItem(name, o?.optString("url").orEmpty())
        }
    }

    /** Ranked search: names starting with the text, then words starting with it, then any match. */
    fun <T> search(list: List<T>, query: String, name: (T) -> String): List<T> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return list
        return list.mapNotNull {
            val n = name(it).lowercase()
            val rank = when {
                n.startsWith(q) -> 0
                n.contains(" $q") -> 1
                n.contains(q) -> 2
                else -> return@mapNotNull null
            }
            rank to it
        }.sortedBy { it.first }.map { it.second }
    }
}
