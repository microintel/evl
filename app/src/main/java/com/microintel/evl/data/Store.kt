package com.microintel.evl.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class Settings {
    var name by mutableStateOf("")
    var goal by mutableIntStateOf(20)
    var speech by mutableStateOf(true)
    var theme by mutableStateOf("auto")       // "light" (White) | "dark" (Black); "auto" only until first start
}

data class ListStats(val new: Int, val learning: Int, val mastered: Int, val due: Int, val total: Int, val read: Int, val learnt: Int)
class Totals(val new: Int, val learning: Int, val mastered: Int, val total: Int)
class DayRow(val date: String, val reviewed: Int, val right: Int, val day: LocalDate)
class Upcoming(val tomorrow: Int, val week: Int, val later: Int)

/**
 * Progress state: in-memory cache backed by SQLite, with a Leitner-style spaced repetition schedule.
 * Everything here is a direct port of store.js.
 */
object Store {
    const val MASTERED = 4          // box >= 4 counts as mastered
    const val MAX_BOX = 5
    private const val DAY = 864_00000L
    private val GAP = intArrayOf(0, 1, 2, 4, 8, 16)   // days until next review per box

    lateinit var db: EvlDb
    private val recs = HashMap<String, Rec>()
    private val daily = HashMap<String, Daily>()
    private var opened = HashSet<String>()
    val settings = Settings()

    /** Bumps on every change, so any composable that reads it refreshes (replaces subscribe/emit). */
    var rev by mutableIntStateOf(0); private set
    private val subs = ArrayList<() -> Unit>()
    fun subscribe(fn: () -> Unit) { subs.add(fn) }
    /** Per-list change counters: a list screen reads only its own, so progress in one list doesn't redraw others. */
    private val listRevs = HashMap<Int, androidx.compose.runtime.MutableIntState>()
    private fun lrs(id: Int) = listRevs.getOrPut(id) { mutableIntStateOf(0) }
    fun listRev(id: Int): Int = lrs(id).intValue
    private fun emit(listId: Int = -1) {
        rev++
        if (listId >= 0) lrs(listId).intValue++ else listRevs.values.forEach { it.intValue++ }
        subs.toList().forEach { it() }
    }

    var persistent = true; private set
    var saveErrors by mutableIntStateOf(0); private set

    private fun safe(block: () -> Unit) = db.async(block) {
        persistent = false
        android.os.Handler(android.os.Looper.getMainLooper()).post { saveErrors++ }
    }

    fun dayKey(d: LocalDate = LocalDate.now()): String = d.toString()          // yyyy-MM-dd
    private fun startOfToday(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun init(database: EvlDb, systemDark: Boolean) {
        db = database
        try {
            db.allWords().forEach { recs[it.id] = it }
            db.allDaily().forEach { daily[it.date] = it }
            db.metaGet("settings")?.let { applySettings(JSONObject(it)) }
            db.metaGet("opened")?.let { s ->
                val a = JSONArray(s)
                opened = HashSet((0 until a.length()).map { a.getString(it) })
            }
        } catch (e: Exception) { persistent = false }
        if (settings.theme != "light" && settings.theme != "dark") settings.theme = if (systemDark) "dark" else "light"
    }

    private fun applySettings(o: JSONObject) {
        settings.name = o.optString("name", settings.name)
        settings.goal = o.optInt("goal", settings.goal)
        settings.speech = o.optBoolean("speech", settings.speech)
        settings.theme = o.optString("theme", settings.theme)
    }

    /* ---------- settings ---------- */
    private fun saveSettings() {
        val s = JSONObject().put("name", settings.name).put("goal", settings.goal).put("speech", settings.speech).put("theme", settings.theme).toString()
        safe { db.metaPut("settings", s) }
        emit()
    }
    fun setName(v: String) { settings.name = v; saveSettings() }
    fun setGoal(v: Int) { settings.goal = v; saveSettings() }
    fun setSpeech(v: Boolean) { settings.speech = v; saveSettings() }
    fun setTheme(v: String) { settings.theme = v; saveSettings() }

    /* ---------- words ---------- */
    fun rec(id: String): Rec? = recs[id]

    fun status(id: String): String {
        val r = recs[id]
        return if (r == null) "new" else if (r.box >= MASTERED) "mastered" else "learning"
    }

    /** Four visible levels per word: new -> opened (read) -> learnt (answered right once) -> mastered. */
    fun level(id: String): String {
        val r = recs[id]
        if (r != null) return if (r.box >= MASTERED) "mastered" else if (r.box >= 1) "learnt" else "opened"
        return if (opened.contains(id)) "opened" else "new"
    }

    fun markOpened(id: String): Boolean {
        if (opened.contains(id) || recs.containsKey(id)) return false
        opened.add(id)
        val s = JSONArray(opened.toList()).toString()
        safe { db.metaPut("opened", s) }
        emit(Words.index[id]?.list ?: -1)
        return true
    }

    fun isDue(id: String): Boolean { val r = recs[id]; return r != null && r.due <= System.currentTimeMillis() }

    fun record(id: String, correct: Boolean) {
        val w = Words.index[id] ?: return
        val now = System.currentTimeMillis()
        val r = recs[id] ?: Rec(id, w.word, w.list)
        r.seen++
        r.last = now
        if (correct) { r.right++; r.box = minOf(MAX_BOX, r.box + 1) } else { r.wrong++; r.box = maxOf(0, r.box - 1) }
        r.due = if (r.box == 0) now else startOfToday() + GAP[r.box] * DAY
        recs[id] = r
        safe { db.putWord(r) }

        val k = dayKey()
        val d = daily[k] ?: Daily(k)
        d.reviewed++
        if (correct) d.right++
        daily[k] = d
        safe { db.putDaily(d) }
        emit(w.list)
    }

    /* ---------- queries ---------- */
    fun listStats(list: WordList): ListStats {
        // one pass, one map lookup per word (same results as status()/level()/isDue())
        var n = 0; var l = 0; var m = 0; var due = 0; var read = 0; var learnt = 0
        val now = System.currentTimeMillis()
        for (w in list.words) {
            val r = recs[w.id]
            if (r == null) { n++; if (opened.contains(w.id)) read++; continue }
            read++
            if (r.box >= MASTERED) m++ else l++
            if (r.box >= 1) learnt++
            if (r.due <= now) due++
        }
        return ListStats(n, l, m, due, list.words.size, read, learnt)
    }

    fun totals(): Totals {
        var n = 0; var l = 0; var m = 0
        for (id in Words.index.keys) when (status(id)) { "new" -> n++; "learning" -> l++; else -> m++ }
        return Totals(n, l, m, Words.index.size)
    }

    fun dueIds(): List<String> {
        val now = System.currentTimeMillis()
        return recs.values.filter { it.due <= now }.sortedBy { it.due }.map { it.id }
    }

    fun upcoming(): Upcoming {
        val t0 = startOfToday(); var tomorrow = 0; var week = 0; var later = 0
        val now = System.currentTimeMillis()
        for (r in recs.values) {
            if (r.due <= now) continue
            val days = Math.floorDiv(r.due - t0, DAY)
            if (days <= 1) tomorrow++ else if (days <= 7) week++ else later++
        }
        return Upcoming(tomorrow, week, later)
    }

    fun dayCount(k: String): Int = daily[k]?.reviewed ?: 0
    fun today(): Daily = daily[dayKey()] ?: Daily(dayKey())

    fun recentDays(n: Int): List<DayRow> {
        val out = ArrayList<DayRow>()
        for (i in n - 1 downTo 0) {
            val d = LocalDate.now().minusDays(i.toLong())
            val k = dayKey(d)
            val x = daily[k]
            out.add(DayRow(k, x?.reviewed ?: 0, x?.right ?: 0, d))
        }
        return out
    }

    fun boxCounts(): IntArray {
        val c = IntArray(6)
        for (r in recs.values) c[r.box]++
        return c
    }

    fun accuracy(): Int? {
        var seen = 0; var right = 0
        for (r in recs.values) { seen += r.seen; right += r.right }
        return if (seen > 0) Math.round(right.toDouble() / seen * 100).toInt() else null
    }

    fun hardest(n: Int = 8): List<Rec> =
        recs.values.filter { it.wrong > 0 }.sortedWith(compareByDescending<Rec> { it.wrong }.thenBy { it.right }).take(n)

    private fun lastTouchedList(): Int? = recs.values.maxByOrNull { it.last }?.list

    fun nextList(): WordList? {
        val last = lastTouchedList()
        if (last != null) {
            val l = Words.lists.firstOrNull { it.id == last }
            if (l != null && listStats(l).mastered < l.words.size) return l
        }
        return Words.lists.firstOrNull { listStats(it).mastered < it.words.size }
    }

    /* ---------- backup / reset (same JSON format as the web app, so backups can be moved between the two) ---------- */
    fun exportData(): JSONObject {
        val words = JSONArray()
        recs.values.forEach {
            words.put(JSONObject().put("id", it.id).put("word", it.word).put("list", it.list).put("box", it.box).put("seen", it.seen)
                .put("right", it.right).put("wrong", it.wrong).put("due", it.due).put("last", it.last))
        }
        val dl = JSONArray()
        daily.values.forEach { dl.put(JSONObject().put("date", it.date).put("reviewed", it.reviewed).put("right", it.right)) }
        return JSONObject()
            .put("app", "evl").put("version", 1).put("exported", Instant.now().toString())
            .put("user", settings.name)
            .put("settings", JSONObject().put("name", settings.name).put("goal", settings.goal).put("speech", settings.speech).put("theme", settings.theme))
            .put("words", words).put("opened", JSONArray(opened.toList())).put("daily", dl)
    }

    private fun num(o: JSONObject, k: String): Long {
        val v = o.opt(k)
        return when (v) { is Number -> v.toLong(); is String -> v.toDoubleOrNull()?.toLong() ?: 0L; else -> 0L }
    }

    fun importData(obj: JSONObject): Int {
        val app = obj.optString("app")
        val arr = obj.optJSONArray("words")
        if ((app != "evl" && app != "lexicon") || arr == null) throw IllegalArgumentException("Not an EVL backup file")
        val words = ArrayList<Rec>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val w = Words.index[r.optString("id")] ?: continue
            words.add(Rec(w.id, w.word, w.list, minOf(MAX_BOX, maxOf(0, num(r, "box").toInt())), num(r, "seen").toInt(),
                num(r, "right").toInt(), num(r, "wrong").toInt(), num(r, "due"), num(r, "last")))
        }
        val dl = ArrayList<Daily>()
        val da = obj.optJSONArray("daily")
        if (da != null) for (i in 0 until da.length()) {
            val d = da.optJSONObject(i) ?: continue
            if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d.optString("date"))) dl.add(Daily(d.getString("date"), num(d, "reviewed").toInt(), num(d, "right").toInt()))
        }
        recs.clear(); words.forEach { recs[it.id] = it }
        daily.clear(); dl.forEach { daily[it.date] = it }
        val op = obj.optJSONArray("opened")
        opened = HashSet()
        if (op != null) for (i in 0 until op.length()) { val id = op.optString(i); if (Words.index.containsKey(id)) opened.add(id) }

        val s = obj.optJSONObject("settings")
        if (s != null) {
            val imported = obj.optString("user", s.optString("name", "")).trim().take(40)
            settings.name = if (imported.isNotEmpty()) imported else settings.name
            val g = s.optInt("goal", 20)
            settings.goal = if (g in listOf(10, 20, 30, 50, 100)) g else 20
            settings.speech = s.optBoolean("speech", true)
            settings.theme = if (s.optString("theme") == "dark") "dark" else "light"
        } else if (obj.optString("user").isNotBlank()) {
            settings.name = obj.optString("user").trim().take(40)
        }
        val settingsJson = JSONObject().put("name", settings.name).put("goal", settings.goal).put("speech", settings.speech).put("theme", settings.theme).toString()
        val openedJson = JSONArray(opened.toList()).toString()
        safe {
            db.clearWords(); db.clearDaily(); db.putWords(words); db.putDailies(dl)
            db.metaPut("opened", openedJson); db.metaPut("settings", settingsJson)
        }
        emit()
        return words.size
    }

    fun resetAll() {
        recs.clear(); daily.clear(); opened.clear()
        safe { db.clearWords(); db.clearDaily(); db.metaPut("opened", "[]") }
        emit()
    }

    fun resetList(listId: Int) {
        val list = Words.lists.firstOrNull { it.id == listId } ?: return
        val ids = list.words.map { it.id }
        ids.forEach { recs.remove(it); opened.remove(it) }
        val openedJson = JSONArray(opened.toList()).toString()
        safe { db.deleteWords(ids); db.metaPut("opened", openedJson) }
        emit(listId)
    }
}
