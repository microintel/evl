package com.microintel.evl.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Word(val id: String, val word: String, val list: Int)
class WordList(val id: Int, val words: List<Word>)

/** Loads words_all.json and exposes the lists + a flat word index (same as data.js). */
object Words {
    val lists = ArrayList<WordList>()
    val index = LinkedHashMap<String, Word>()

    fun load(ctx: Context) {
        if (lists.isNotEmpty()) return
        val raw = JSONObject(ctx.assets.open("words_all.json").bufferedReader().use { it.readText() })
        val keys = raw.keys().asSequence().map { it.toInt() }.sorted().toList()
        for (n in keys) {
            val arr: JSONArray = raw.getJSONObject(n.toString()).getJSONArray("words")
            val ws = ArrayList<Word>()
            for (i in 0 until arr.length()) {
                val item = arr.get(i)
                val w = if (item is JSONObject) item.getString("word") else item.toString()
                val o = Word("$n|$w", w, n)
                index[o.id] = o
                ws.add(o)
            }
            lists.add(WordList(n, ws))
        }
    }

    fun list(n: Int): WordList? = lists.firstOrNull { it.id == n }
    fun all(): List<Word> = lists.flatMap { it.words }
}
