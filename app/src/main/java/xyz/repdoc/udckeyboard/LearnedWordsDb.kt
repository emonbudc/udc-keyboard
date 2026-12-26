package xyz.repdoc.udckeyboard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** One stored clipboard entry. Pinned entries survive "Clear all". */
data class ClipboardItem(
    val id: Long,
    val text: String,
    val pinned: Boolean,
    val copiedAt: Long
)

/**
 * Local user data (plain SQLiteOpenHelper instead of Room to avoid new
 * dependencies; decision recorded in replica/build-log.md). Everything
 * stays on the phone — no internet permission exists in this app.
 *
 * Tables:
 * - learned_words (phase 2): phonetic word choices (roman, bangla, count).
 * - user_bigrams (phase 4): next-word pairs the user actually typed
 *   (prev, next, count), ranked before the bundled bigram data.
 * - clipboard_items (phase 4): recent copied texts, capped, pinnable.
 *   Captured only while the IME window is visible (Android restricts
 *   background clipboard access); password-field text is never stored
 *   (the service checks the editor type before recording).
 */
class LearnedWordsDb(context: Context) :
    SQLiteOpenHelper(context, "udc_keyboard.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        createTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 -> v2 adds user_bigrams and clipboard_items; learned_words kept.
        createTables(db)
    }

    private fun createTables(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS learned_words (" +
                "roman TEXT NOT NULL, bangla TEXT NOT NULL, " +
                "count INTEGER NOT NULL DEFAULT 1, last_used INTEGER NOT NULL, " +
                "PRIMARY KEY (roman, bangla))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS user_bigrams (" +
                "prev TEXT NOT NULL, next TEXT NOT NULL, " +
                "count INTEGER NOT NULL DEFAULT 1, last_used INTEGER NOT NULL, " +
                "PRIMARY KEY (prev, next))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS clipboard_items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "text TEXT NOT NULL, pinned INTEGER NOT NULL DEFAULT 0, " +
                "copied_at INTEGER NOT NULL)"
        )
    }

    // ---- learned words -------------------------------------------------

    fun record(roman: String, bangla: String) {
        if (roman.isBlank() || bangla.isBlank()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.execSQL(
            "UPDATE learned_words SET count = count + 1, last_used = ? " +
                "WHERE roman = ? AND bangla = ?",
            arrayOf(now.toString(), roman, bangla)
        )
        if (countOf(db, roman, bangla) == 0) {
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
        writableDatabase.delete("user_bigrams", null, null)
    }

    // ---- user bigrams (next-word learning) -----------------------------

    fun recordBigram(prev: String, next: String) {
        if (prev.isBlank() || next.isBlank() || prev == next) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.execSQL(
            "UPDATE user_bigrams SET count = count + 1, last_used = ? " +
                "WHERE prev = ? AND next = ?",
            arrayOf(now.toString(), prev, next)
        )
        var exists = false
        db.rawQuery(
            "SELECT count FROM user_bigrams WHERE prev = ? AND next = ?",
            arrayOf(prev, next)
        ).use { c -> exists = c.moveToFirst() }
        if (!exists) {
            db.insertWithOnConflict(
                "user_bigrams", null,
                ContentValues().apply {
                    put("prev", prev)
                    put("next", next)
                    put("count", 1)
                    put("last_used", now)
                },
                SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    /** Next words the user typed after [prev], most used first. */
    fun userNextWords(prev: String, limit: Int = 5): List<String> {
        if (prev.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT next FROM user_bigrams WHERE prev = ? " +
                "ORDER BY count DESC, last_used DESC LIMIT ?",
            arrayOf(prev, limit.toString())
        ).use { c -> while (c.moveToNext()) result.add(c.getString(0)) }
        return result
    }

    // ---- clipboard ------------------------------------------------------

    /**
     * Store a copied text. Duplicates only refresh the timestamp (and keep
     * their pin). Unpinned history is capped at [MAX_UNPINNED]; pinned
     * entries are never auto-deleted.
     */
    fun addClipboard(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var existingId = -1L
        db.rawQuery(
            "SELECT id FROM clipboard_items WHERE text = ?",
            arrayOf(text)
        ).use { c -> if (c.moveToFirst()) existingId = c.getLong(0) }
        if (existingId >= 0) {
            db.execSQL(
                "UPDATE clipboard_items SET copied_at = ? WHERE id = ?",
                arrayOf(now.toString(), existingId.toString())
            )
        } else {
            db.insert(
                "clipboard_items", null,
                ContentValues().apply {
                    put("text", text)
                    put("pinned", 0)
                    put("copied_at", now)
                }
            )
        }
        // Cap unpinned entries: delete the oldest beyond the limit.
        db.execSQL(
            "DELETE FROM clipboard_items WHERE pinned = 0 AND id NOT IN " +
                "(SELECT id FROM clipboard_items WHERE pinned = 0 " +
                "ORDER BY copied_at DESC LIMIT ?)",
            arrayOf(MAX_UNPINNED.toString())
        )
    }

    /** Pinned first, then most recent. */
    fun clipboardItems(): List<ClipboardItem> {
        val result = mutableListOf<ClipboardItem>()
        readableDatabase.rawQuery(
            "SELECT id, text, pinned, copied_at FROM clipboard_items " +
                "ORDER BY pinned DESC, copied_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    ClipboardItem(
                        id = c.getLong(0),
                        text = c.getString(1),
                        pinned = c.getInt(2) != 0,
                        copiedAt = c.getLong(3)
                    )
                )
            }
        }
        return result
    }

    fun deleteClipboard(id: Long) {
        writableDatabase.delete("clipboard_items", "id = ?", arrayOf(id.toString()))
    }

    fun toggleClipboardPin(id: Long) {
        writableDatabase.execSQL(
            "UPDATE clipboard_items SET pinned = 1 - pinned WHERE id = ?",
            arrayOf(id.toString())
        )
    }

    /** Remove every unpinned entry; pinned entries stay. */
    fun clearClipboard() {
        writableDatabase.delete("clipboard_items", "pinned = 0", null)
    }

    companion object {
        const val MAX_UNPINNED = 30
    }
}
