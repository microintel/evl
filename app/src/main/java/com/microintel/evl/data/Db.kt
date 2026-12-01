package com.microintel.evl.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/** Progress record of one word (same fields as the web app's IndexedDB 'words' store). */
class Rec(
    val id: String, val word: String, val list: Int,
    var box: Int = 0, var seen: Int = 0, var right: Int = 0, var wrong: Int = 0,
    var due: Long = 0, var last: Long = 0
)

class Daily(val date: String, var reviewed: Int = 0, var right: Int = 0)

/**
 * SQLite storage. Mirrors the four IndexedDB stores of the web app:
 * words (per-word progress), daily (per-day activity), meta (settings etc.), defs (cached online lookups).
 */
class EvlDb(private val ctx: Context) : SQLiteOpenHelper(ctx, "evl.db", null, 1) {

    private val writer = Executors.newSingleThreadExecutor()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE words (id TEXT PRIMARY KEY, word TEXT NOT NULL, list_no INTEGER NOT NULL, box INTEGER NOT NULL, seen INTEGER NOT NULL, right_n INTEGER NOT NULL, wrong_n INTEGER NOT NULL, due INTEGER NOT NULL, last_ts INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_words_due ON words(due)")
        db.execSQL("CREATE TABLE daily (date TEXT PRIMARY KEY, reviewed INTEGER NOT NULL, right_n INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        db.execSQL("CREATE TABLE defs (k TEXT PRIMARY KEY, data TEXT, ts INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    /** Runs a write on a background thread so taps never wait for the disk. */
    fun async(block: () -> Unit, onError: (Throwable) -> Unit = {}) {
        writer.execute { try { block() } catch (t: Throwable) { onError(t) } }
    }

    /* ---------- words ---------- */
    fun allWords(): List<Rec> {
        val out = ArrayList<Rec>()
        readableDatabase.rawQuery("SELECT id, word, list_no, box, seen, right_n, wrong_n, due, last_ts FROM words", null).use { c ->
            while (c.moveToNext()) out.add(Rec(c.getString(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getInt(6), c.getLong(7), c.getLong(8)))
        }
        return out
    }

    private fun values(r: Rec) = ContentValues().apply {
        put("id", r.id); put("word", r.word); put("list_no", r.list); put("box", r.box); put("seen", r.seen)
        put("right_n", r.right); put("wrong_n", r.wrong); put("due", r.due); put("last_ts", r.last)
    }

    fun putWord(r: Rec) { writableDatabase.insertWithOnConflict("words", null, values(r), SQLiteDatabase.CONFLICT_REPLACE) }

    fun putWords(list: Collection<Rec>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            list.forEach { db.insertWithOnConflict("words", null, values(it), SQLiteDatabase.CONFLICT_REPLACE) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun clearWords() { writableDatabase.delete("words", null, null) }

    fun deleteWords(ids: Collection<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { db.delete("words", "id = ?", arrayOf(it)) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /* ---------- daily ---------- */
    fun allDaily(): List<Daily> {
        val out = ArrayList<Daily>()
        readableDatabase.rawQuery("SELECT date, reviewed, right_n FROM daily", null).use { c ->
            while (c.moveToNext()) out.add(Daily(c.getString(0), c.getInt(1), c.getInt(2)))
        }
        return out
    }

    fun putDaily(d: Daily) {
        val cv = ContentValues().apply { put("date", d.date); put("reviewed", d.reviewed); put("right_n", d.right) }
        writableDatabase.insertWithOnConflict("daily", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun putDailies(list: Collection<Daily>) {
        val db = writableDatabase
        db.beginTransaction()
        try { list.forEach { putDaily(it) }; db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    fun clearDaily() { writableDatabase.delete("daily", null, null) }

    /* ---------- meta (settings, rewards, tests, reels prefs …, stored as JSON text) ---------- */
    fun metaGet(key: String): String? =
        readableDatabase.rawQuery("SELECT v FROM meta WHERE k = ?", arrayOf(key)).use { if (it.moveToFirst()) it.getString(0) else null }

    fun metaPut(key: String, value: String) {
        val cv = ContentValues().apply { put("k", key); put("v", value) }
        writableDatabase.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /* ---------- defs (cache of online dictionary / picture lookups) ---------- */
    class Cached(val data: String?, val ts: Long)

    fun cacheGet(key: String): Cached? =
        readableDatabase.rawQuery("SELECT data, ts FROM defs WHERE k = ?", arrayOf(key)).use {
            if (it.moveToFirst()) Cached(if (it.isNull(0)) null else it.getString(0), it.getLong(1)) else null
        }

    fun cachePut(key: String, data: String?) {
        val cv = ContentValues().apply { put("k", key); if (data == null) putNull("data") else put("data", data); put("ts", System.currentTimeMillis()) }
        writableDatabase.insertWithOnConflict("defs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /* ---------- bundled lexicon (read-only SQLite shipped in assets) ---------- */
    @Volatile private var lexDb: SQLiteDatabase? = null

    @Synchronized
    fun lexicon(): SQLiteDatabase {
        lexDb?.let { return it }
        val target = ctx.getDatabasePath("lexicon.db")
        val stamp = File(target.parentFile, "lexicon.db.v1")
        if (!target.exists() || !stamp.exists()) {
            target.parentFile?.mkdirs()
            ctx.assets.open("lexicon.db").use { input -> FileOutputStream(target).use { input.copyTo(it) } }
            stamp.writeText("1")
        }
        val db = SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
        lexDb = db
        return db
    }

    fun lexiconJson(word: String): String? =
        lexicon().rawQuery("SELECT json FROM lexicon WHERE word = ?", arrayOf(word)).use { if (it.moveToFirst()) it.getString(0) else null }
}
