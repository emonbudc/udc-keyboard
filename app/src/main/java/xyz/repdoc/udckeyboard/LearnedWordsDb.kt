package xyz.repdoc.udckeyboard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * User dictionary learning foundation (phase 2): every committed phonetic
 * word is recorded as (roman, bangla, count, last_used). Plain
 * SQLiteOpenHelper instead of Room to avoid new dependencies for now;
 * suggestions will read this in phase 3. Data never leaves the phone.
 */
class LearnedWordsDb(context: Context) :
    SQLiteOpenHelper(context, "udc_keyboard.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE learned_words (" +
                "roman TEXT NOT NULL, bangla TEXT NOT NULL, " +
                "count INTEGER NOT NULL DEFAULT 1, last_used INTEGER NOT NULL, " +
                "PRIMARY KEY (roman, bangla))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No migrations yet (version 1).
    }

    fun record(roman: String, bangla: String) {
        if (roman.isBlank() || bangla.isBlank()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val updated = db.execSQL(
            "UPDATE learned_words SET count = count + 1, last_used = ? " +
                "WHERE roman = ? AND bangla = ?",
            arrayOf(now.toString(), roman, bangla)
        ).let {
            // execSQL returns Unit; check via a follow-up query count instead.
            countOf(db, roman, bangla)
        }
        if (updated == 0) {
            db.insertWithOnConflict(
                "learned_words", null,
                ContentValues().apply {
                    put("roman", roman)
                    put("bangla", bangla)
                    put("count", 1)
                    put("last_used", now)
                },
                SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    private fun countOf(db: SQLiteDatabase, roman: String, bangla: String): Int {
        db.rawQuery(
            "SELECT count FROM learned_words WHERE roman = ? AND bangla = ?",
            arrayOf(roman, bangla)
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Learned Bangla words whose typed Roman starts with [romanPrefix], most used first. */
    fun matchesForPrefix(romanPrefix: String, limit: Int = 5): List<String> {
        if (romanPrefix.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT bangla FROM learned_words WHERE roman LIKE ? " +
                "ORDER BY count DESC, last_used DESC LIMIT ?",
            arrayOf("$romanPrefix%", limit.toString())
        ).use { c -> while (c.moveToNext()) result.add(c.getString(0)) }
        return result
    }

    fun totalWords(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM learned_words", null)
            .use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun clear() {
        writableDatabase.delete("learned_words", null, null)
    }
}
