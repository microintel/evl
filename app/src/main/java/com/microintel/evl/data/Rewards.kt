package com.microintel.evl.data

import android.provider.Settings as AndroidSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.microintel.evl.EvlApp
import com.microintel.evl.util.Sfx
import com.microintel.evl.util.Speech
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.random.Random

class BannerData(val icon: String, val title: String, val sub: String?, val ms: Long)
class FloatData(val id: Long, val text: String, val icon: String?, val at: Offset?)
class ConfettiReq(val n: Int, val id: Int)
class Level(val i: Int, val name: String, val base: Int, val next: Int?, val pct: Float, val max: Boolean)
class Badge(val id: String, val icon: String, val name: String, val hint: String)

/** Visual feedback state; the UI host (ui/Fx.kt) draws it. */
object Fx {
    val banners = mutableStateListOf<BannerData>()
    val floats = mutableStateListOf<FloatData>()
    var combo by mutableIntStateOf(0)
    var lucky by mutableStateOf(false)
    var flashTick by mutableIntStateOf(0)
    var flashOk by mutableStateOf(true)
    var shakeTick by mutableIntStateOf(0)
    var confetti by mutableStateOf<ConfettiReq?>(null)
    var comboPop by mutableIntStateOf(0)
    var chestOpen by mutableStateOf(false)
    var chestResult by mutableStateOf<String?>(null)
    var studying by mutableStateOf(false)          // hides the bottom tabs, like body.studying
    var popupsLow by mutableStateOf(false)         // study cards: show popups at the bottom, clear of the question
}

/**
 * Rewards: XP + levels, combo, lucky words, badges, streak freeze, daily-goal celebration,
 * mystery chest, confetti, sounds. Persisted as one JSON value in the meta table (key 'rewards').
 */
object Rewards {
    private const val KEY = "rewards"
    private const val XP_CORRECT = 10
    private const val LUCKY_CHANCE = 0.12
    private const val MAX_FREEZES = 3
    val LEVELS = listOf("Beginner" to 0, "Learner" to 100, "Explorer" to 300, "Scholar" to 700, "Expert" to 1400, "Master" to 2500)
    val BADGES = listOf(
        Badge("first10", "rocket", "First 10 words", "Practise 10 words"),
        Badge("streak7", "fire", "7-day streak", "Study 7 days in a row"),
        Badge("quiz100", "perfect", "100% quiz", "Finish a quiz with no mistakes")
    )

    var xp by mutableIntStateOf(0); private set
    val badges = mutableStateMapOf<String, Long>()
    var freezes by mutableIntStateOf(1); private set
    private var frozen: List<String> = emptyList()
    private var freezeAt = 0
    private var chestDate by mutableStateOf("")
    private var chestRaw by mutableStateOf("locked")
    var best by mutableIntStateOf(0); private set
    private var goalDay = ""
    private var reelsDate = ""
    private val reelsIds = ArrayList<String>()
    var reelsCount by mutableIntStateOf(0); private set
    private var notice = ""
    private var fxId = 0L
    private var confettiId = 0

    private fun today() = Store.dayKey()
    private fun reduce(): Boolean = try {
        AndroidSettings.Global.getFloat(EvlApp.instance.contentResolver, AndroidSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) { false }

    private fun save() {
        val o = JSONObject()
            .put("xp", xp)
            .put("badges", JSONObject().also { b -> badges.forEach { (k, v) -> b.put(k, v) } })
            .put("freezes", freezes).put("frozen", JSONArray(frozen)).put("freezeAt", freezeAt)
            .put("chest", JSONObject().put("date", chestDate).put("state", chestRaw))
            .put("best", best).put("goalDay", goalDay)
            .put("reels", JSONObject().put("date", reelsDate).put("ids", JSONArray(reelsIds)))
        val s = o.toString()
        Store.db.async({ Store.db.metaPut(KEY, s) })
    }

    /* ---------- init ---------- */
    fun init() {
        try {
            Store.db.metaGet(KEY)?.let { s ->
                val o = JSONObject(s)
                xp = o.optInt("xp", 0)
                o.optJSONObject("badges")?.let { b -> b.keys().forEach { k -> badges[k] = b.optLong(k) } }
                freezes = o.optInt("freezes", 1)
                o.optJSONArray("frozen")?.let { a -> frozen = (0 until a.length()).map { a.getString(it) } }
                freezeAt = o.optInt("freezeAt", 0)
                o.optJSONObject("chest")?.let { chestDate = it.optString("date"); chestRaw = it.optString("state", "locked") }
                best = o.optInt("best", 0)
                goalDay = o.optString("goalDay", "")
                o.optJSONObject("reels")?.let { r ->
                    reelsDate = r.optString("date"); reelsIds.clear()
                    r.optJSONArray("ids")?.let { a -> for (i in 0 until a.length()) reelsIds.add(a.getString(i)) }
                }
            }
        } catch (_: Exception) { /* storage unavailable: rewards just won't persist */ }
        reelsCount = if (reelsDate == today()) reelsIds.size else 0
        autoFreeze()
        streakRewards()
        var lastKey = today(); var lastRev = Store.today().reviewed
        Store.subscribe {                      // daily goal celebration: fires once, the moment the ring fills
            val k = today(); val r = Store.today().reviewed
            if (k == lastKey && r > lastRev && r >= Store.settings.goal && goalDay != k) {
                goalDay = k; save()
                banner("goal", "Daily goal reached!", "$r words today", 3400)
                sound("goal"); confetti(130)
            }
            lastKey = k; lastRev = r
        }
    }

    /* ---------- XP + levels ---------- */
    fun level(x: Int = xp): Level {
        var i = 0
        LEVELS.forEachIndexed { j, (_, base) -> if (x >= base) i = j }
        val base = LEVELS[i].second
        val next = LEVELS.getOrNull(i + 1)?.second
        return Level(i, LEVELS[i].first, base, next, if (next == null) 1f else (x - base).toFloat() / (next - base), next == null)
    }

    private fun addXp(n: Int) {
        val before = level().i
        xp += n; save()
        val after = level()
        if (after.i > before) { banner("up", "Level up!", "You are now ${after.name}", 3200); sound("level"); confetti(110) }
    }

    /* ---------- streak (with freeze) ---------- */
    fun streak(): Int {                         // like Store streak, but a frozen day does not break the chain
        var d = LocalDate.now()
        val fz = frozen.toSet()
        if (Store.dayCount(Store.dayKey(d)) <= 0) d = d.minusDays(1)
        var n = 0
        while (true) {
            val k = Store.dayKey(d)
            if (Store.dayCount(k) > 0) n++ else if (!fz.contains(k)) break
            d = d.minusDays(1)
        }
        return n
    }

    private fun autoFreeze() {                  // missed yesterday but had a streak -> spend a freeze to keep it
        val y = LocalDate.now().minusDays(1); val yk = Store.dayKey(y)
        if (freezes < 1 || Store.dayCount(yk) > 0 || frozen.contains(yk)) return
        val bk = Store.dayKey(y.minusDays(1))
        if (Store.dayCount(bk) > 0 || frozen.contains(bk)) {
            freezes--; frozen = (frozen + yk).takeLast(40); save()
            notice = "Streak freeze saved your streak"
        }
    }

    private fun streakRewards() {               // +1 freeze for every 7 days of streak
        val s = streak(); val step = (s / 7) * 7
        if (step > freezeAt) {
            freezeAt = step
            if (freezes < MAX_FREEZES) { freezes++; banner("snow", "Streak freeze earned", "It protects one missed day") }
            save()
        } else if (step < freezeAt) { freezeAt = step; save() }
    }

    fun takeNotice(): String { val n = notice; notice = ""; return n }

    /* ---------- badges ---------- */
    private fun earn(id: String) {
        val b = BADGES.first { it.id == id }
        badges[id] = System.currentTimeMillis(); save()
        banner(b.icon, "Badge unlocked", b.name, 3200); sound("level"); confetti(70)
    }

    private fun checkBadges(quiz100: Boolean = false) {
        val t = Store.totals()
        if (!badges.containsKey("first10") && t.total - t.new >= 10) earn("first10")
        if (!badges.containsKey("streak7") && streak() >= 7) earn("streak7")
        if (!badges.containsKey("quiz100") && quiz100) earn("quiz100")
    }

    /* ---------- study / blitz session: combo, lucky word, feedback ---------- */
    fun beginSession() { Fx.combo = 0; Fx.lucky = false }
    fun endSession() { Fx.combo = 0; Fx.lucky = false }

    fun beginWord(first: Boolean = true) {      // random bonus: sometimes a word is worth double
        Fx.lucky = first && Random.nextDouble() < LUCKY_CHANCE
        if (Fx.lucky) { sound("lucky"); vib(20, 30, 20) }
    }

    /** Call once per first attempt, after Store.record(). */
    fun answered(correct: Boolean, anchor: Offset? = null) {
        val gain = if (Fx.lucky) XP_CORRECT * 2 else XP_CORRECT
        if (correct) {
            Fx.combo++
            Fx.comboPop++
            addXp(gain)
            float("+$gain XP", anchor, if (Fx.lucky) "clover" else null)
            sound("ok"); vib(25); flash(true)
            if (Fx.combo >= 5 && Fx.combo % 5 == 0) { sound("combo"); confetti(30) }
        } else {
            Fx.combo = 0
            sound("bad"); vib(70, 40, 70); flash(false)
        }
        Fx.lucky = false
        streakRewards(); checkBadges()
    }

    private fun flash(ok: Boolean) {
        if (reduce()) return
        Fx.flashOk = ok; Fx.flashTick++
        if (!ok) Fx.shakeTick++
    }

    /* ---------- finishing a study session ---------- */
    fun stars(acc: Int): Int = if (acc >= 90) 3 else if (acc >= 70) 2 else 1

    fun completeSession(acc: Int, total: Int, mode: String, clean: Boolean = true) {
        val n = stars(acc)
        confetti(40 + n * 40)
        checkBadges(clean && mode == "quiz" && acc == 100 && total >= 5)
        sessionDone()
    }

    fun starSounds(n: Int): List<Long> = (1..n).map { 250L + it * 280L }

    /* ---------- daily mystery chest ---------- */
    fun chestState(): String = if (chestDate == today()) chestRaw else "locked"

    fun sessionDone() {                         // first finished session of the day unlocks the chest
        if (chestState() != "locked") return
        chestDate = today(); chestRaw = "ready"; save()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ openChest() }, 900)
    }

    fun openChest() {
        if (chestState() != "ready" || Fx.chestOpen) return
        Fx.chestResult = null
        Fx.chestOpen = true
    }

    /** Called when the chest is tapped: rolls the prize and returns its text. */
    fun rollChest(): String {
        chestDate = today(); chestRaw = "opened"
        val r = Random.nextDouble()
        val text: String
        if (r < 0.7) { val g = Random.nextInt(20, 51); addXp(g); text = "+$g XP" }
        else if (r < 0.93 || freezes >= MAX_FREEZES) { val g = if (r < 0.93) Random.nextInt(60, 101) else 100; addXp(g); text = "+$g XP · jackpot!" }
        else { freezes++; text = "+1 streak freeze" }
        save()
        sound("chest"); vib(30, 40, 60)
        return text
    }

    /* ---------- reels: live "words learned today" ---------- */
    fun reelsToday(): Int = reelsCount

    fun reelSeen(id: String): Pair<Int, Boolean> {
        if (reelsDate != today()) { reelsDate = today(); reelsIds.clear() }
        val isNew = !reelsIds.contains(id)
        if (isNew) { reelsIds.add(id); addXp(2); save(); checkBadges() }
        reelsCount = reelsIds.size
        return reelsCount to isNew
    }

    /* ---------- timed challenge high score ---------- */
    fun setBest(n: Int): Boolean { if (n > best) { best = n; save(); return true }; return false }

    /* ---------- visual + audio helpers ---------- */
    fun float(text: String, anchor: Offset? = null, icon: String? = null) {
        val f = FloatData(fxId++, text, icon, anchor)
        Fx.floats.add(f)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ Fx.floats.remove(f) }, 1200)
    }

    fun banner(icon: String, title: String, sub: String?, ms: Long = 2800) { Fx.banners.add(BannerData(icon, title, sub, ms)) }

    fun confetti(n: Int = 90) { if (reduce()) return; Fx.confetti = ConfettiReq(n, confettiId++) }

    fun sound(name: String) = Sfx.play(name)
    fun vibrate(vararg p: Long) = Speech.vibrate(EvlApp.instance, *p)
    private fun vib(a: Int, b: Int = -1, c: Int = -1) {
        if (b < 0) vibrate(a.toLong()) else vibrate(a.toLong(), b.toLong(), c.toLong())
    }
}
