package com.microintel.evl.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class Def(val pos: String, val def: String, val example: String)

class Entry(
    val word: String,
    var phonetic: String,
    val defs: List<Def>,
    val examples: MutableList<String>,
    val local: Boolean,
    var audio: String = "",
    val syl: Int = 0
)

private class Api(val phonetic: String, val audio: String, val defs: List<Def>, val examples: List<String>)
private class ApiRes(val data: Api?, val failed: Boolean)

/**
 * Word data, all from real dictionaries:
 *  - lexicon.db (bundled SQLite built from lexicon.json: WordNet meanings/examples/synonyms/family, CMU IPA, lemminflect forms)
 *  - dictionaryapi.dev (live): recorded pronunciation, extra examples, and entries for the few words WordNet lacks.
 */
object Dictionary {
    private const val WEEK = 604_800_000L
    private const val MONTH = 30 * 86_400_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val mem = ConcurrentHashMap<String, Entry>()          // merged entries
    private val missing = ConcurrentHashMap.newKeySet<String>()   // known to have no definition anywhere
    private val localChecked = ConcurrentHashMap.newKeySet<String>()
    private val inflight = ConcurrentHashMap<String, Deferred<Entry?>>()
    private val failedSet = ConcurrentHashMap.newKeySet<String>()
    private val tried = ConcurrentHashMap.newKeySet<String>()     // asked the live service this session
    private val apiMem = ConcurrentHashMap<String, Api>()
    private val apiNull = ConcurrentHashMap.newKeySet<String>()   // live service answered "no such word"

    private fun key(w: String) = w.lowercase().trim()
    fun failed(w: String) = failedSet.contains(key(w))

    /** Makes sure the bundled lexicon database is copied out of the APK (first launch only). Call off the main thread. */
    fun init() { Store.db.lexicon() }

    /* ---------- local lexicon ---------- */
    fun raw(w: String): JSONObject? {
        val s = try { Store.db.lexiconJson(key(w)) } catch (_: Exception) { null } ?: return null
        return try { JSONObject(s) } catch (_: Exception) { null }
    }

    private fun loadLocal(k: String): Entry? {
        mem[k]?.let { return it }
        if (!localChecked.add(k)) return mem[k]
        val r = raw(k) ?: return null
        val ms = r.optJSONArray("meanings") ?: return null
        if (ms.length() == 0) return null
        val defs = (0 until ms.length()).map { val m = ms.getJSONObject(it); Def(m.optString("pos"), m.optString("def"), m.optString("ex")) }
        val ex = r.optJSONArray("examples")
        val examples = ArrayList<String>()
        if (ex != null) for (i in 0 until ex.length()) examples.add(ex.getString(i))
        val e = Entry(k, r.optString("ipa"), defs, examples, true, "", r.optInt("syl"))
        mem[k] = e
        return e
    }

    private fun exCount(e: Entry) = e.defs.count { it.example.isNotEmpty() } + e.examples.size

    /** Entry if it is already known without waiting (bundled lexicon or earlier lookup), otherwise null. */
    fun peek(w: String): Entry? { val k = key(w); return mem[k] ?: loadLocal(k) }

    /** True when peek() is final: an entry exists, or the word is known to have none. */
    fun resolved(w: String): Boolean { val k = key(w); return peek(k) != null || missing.contains(k) }

    /* ---------- dictionaryapi.dev ---------- */
    private fun parseApi(k: String, arr: JSONArray?): Api? {
        if (arr == null || arr.length() == 0) return null
        val defs = ArrayList<Def>(); val examples = ArrayList<String>()
        var audio = ""; var phonetic = ""
        for (i in 0 until arr.length()) {
            val entry = arr.optJSONObject(i) ?: continue
            if (phonetic.isEmpty()) phonetic = entry.optString("phonetic")
            val ph = entry.optJSONArray("phonetics")
            if (ph != null) for (j in 0 until ph.length()) {
                val p = ph.optJSONObject(j) ?: continue
                if (phonetic.isEmpty()) phonetic = p.optString("text")
                val a = p.optString("audio")
                if (a.isNotEmpty() && (audio.isEmpty() || Regex("-us\\.").containsMatchIn(a))) audio = a
            }
            val ms = entry.optJSONArray("meanings") ?: continue
            for (j in 0 until ms.length()) {
                val m = ms.optJSONObject(j) ?: continue
                val ds = m.optJSONArray("definitions") ?: continue
                for (q in 0 until ds.length()) {
                    val ex = ds.optJSONObject(q)?.optString("example") ?: ""
                    if (ex.isNotEmpty() && !examples.contains(ex)) examples.add(ex)
                }
                val d = ds.optJSONObject(0)
                val text = d?.optString("definition") ?: ""
                if (d != null && text.isNotEmpty() && defs.size < 3) defs.add(Def(m.optString("partOfSpeech"), text, d.optString("example")))
            }
        }
        if (defs.isEmpty() && audio.isEmpty()) return null
        return Api(phonetic, audio, defs, examples)
    }

    private fun apiToJson(a: Api?): String? {
        if (a == null) return null
        val o = JSONObject().put("phonetic", a.phonetic).put("audio", a.audio).put("examples", JSONArray(a.examples))
        val ds = JSONArray(); a.defs.forEach { ds.put(JSONObject().put("pos", it.pos).put("def", it.def).put("example", it.example)) }
        return o.put("defs", ds).toString()
    }

    private fun apiFromJson(s: String): Api {
        val o = JSONObject(s)
        val ds = o.getJSONArray("defs"); val ex = o.getJSONArray("examples")
        return Api(o.optString("phonetic"), o.optString("audio"),
            (0 until ds.length()).map { val d = ds.getJSONObject(it); Def(d.optString("pos"), d.optString("def"), d.optString("example")) },
            (0 until ex.length()).map { ex.getString(it) })
    }

    private suspend fun fetchApi(k: String): ApiRes = withContext(Dispatchers.IO) {
        tried.add(k)
        apiMem[k]?.let { return@withContext ApiRes(it, false) }
        if (apiNull.contains(k)) return@withContext ApiRes(null, false)
        try {
            val c = Store.db.cacheGet("api:$k")
            if (c != null && System.currentTimeMillis() - c.ts < (if (c.data != null) MONTH else WEEK)) {
                if (c.data == null) { apiNull.add(k); return@withContext ApiRes(null, false) }
                val a = apiFromJson(c.data); apiMem[k] = a
                return@withContext ApiRes(a, false)
            }
        } catch (_: Exception) { /* ignore */ }
        try {
            val res = Net.get("https://api.dictionaryapi.dev/api/v2/entries/en/" + URLEncoder.encode(k, "UTF-8"), 6000)
            if (res.code == 404) {
                apiNull.add(k); try { Store.db.cachePut("api:$k", null) } catch (_: Exception) {}
                return@withContext ApiRes(null, false)
            }
            if (res.code !in 200..299) throw RuntimeException("HTTP ${res.code}")
            val a = parseApi(k, JSONArray(res.body))
            if (a != null) apiMem[k] = a else apiNull.add(k)
            try { Store.db.cachePut("api:$k", apiToJson(a)) } catch (_: Exception) {}
            ApiRes(a, false)
        } catch (_: Exception) {
            failedSet.add(k)          // offline or timeout: not cached, so it is retried later
            ApiRes(null, true)
        }
    }

    // add what the live service knows (audio, extra examples) to a local entry, in place
    private fun merge(e: Entry, api: Api?) {
        if (api == null) return
        if (api.audio.isNotEmpty()) e.audio = api.audio
        if (e.phonetic.isEmpty() && api.phonetic.isNotEmpty()) e.phonetic = api.phonetic
        val have = HashSet<String>(); have.addAll(e.examples); e.defs.forEach { have.add(it.example) }
        for (x in api.examples) {
            if (e.examples.size + e.defs.count { it.example.isNotEmpty() } >= 4) break
            if (!have.contains(x)) { e.examples.add(x); have.add(x) }
        }
    }

    /** Recorded pronunciation, if the live service has been asked for this word already. */
    fun audioUrl(w: String): String {
        val k = key(w)
        val a = mem[k]?.audio ?: ""
        return if (a.isNotEmpty()) a else apiMem[k]?.audio ?: ""
    }

    fun warmAudio(w: String) {
        val k = key(w)
        if (audioUrl(k).isNotEmpty() || apiMem.containsKey(k) || apiNull.contains(k)) return
        scope.launch {
            val r = fetchApi(k)
            val e = mem[k] ?: loadLocal(k)
            if (e != null && r.data != null) merge(e, r.data)
        }
    }

    /* ---------- lookup ---------- */
    suspend fun lookup(word: String): Entry? {
        val k = key(word)
        val known = withContext(Dispatchers.IO) { peek(k) }
        if (known != null && !(known.local && exCount(known) == 0 && !tried.contains(k))) {
            if (known.local && known.audio.isEmpty()) warmAudio(k)       // fill in audio / extra examples in the background
            return known
        }
        val job = inflight.computeIfAbsent(k) {
            scope.async(start = CoroutineStart.LAZY) {
                val local = peek(k)
                failedSet.remove(k)
                if (local != null) {           // local entry with no example at all: give the live service a moment
                    val api = withTimeoutOrNull(2500) { fetchApi(k) }
                    merge(local, api?.data)
                    local
                } else if (missing.contains(k)) {
                    null
                } else {
                    val r = fetchApi(k)
                    val api = r.data
                    if (api == null || api.defs.isEmpty()) {
                        if (!r.failed) missing.add(k)
                        null
                    } else {
                        val e = Entry(k, api.phonetic, api.defs, api.examples.filter { x -> api.defs.none { it.example == x } }.take(3).toMutableList(), false, api.audio)
                        mem[k] = e
                        e
                    }
                }
            }
        }
        job.start()
        return try { job.await() } finally { inflight.remove(k, job) }
    }

    suspend fun prefetch(words: List<String>) {
        for (w in words) { if (!resolved(w) || audioUrl(w).isEmpty()) lookup(w) }
    }
}
