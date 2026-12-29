/*
 * Kalp Ritmi — alışkanlığa özel hızlı notların SQLite deposu.
 */
package org.isoron.uhabits.activities.habits.show.views

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.isoron.uhabits.utils.DatabaseUtils

data class KrNote(
    val id: Long,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long
)

class KrNotesStore(private val context: Context) {

    private fun open(): SQLiteDatabase? {
        return try {
            val file = DatabaseUtils.getDatabaseFile(context)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        } catch (_: Throwable) {
            null
        }
    }

    fun list(habitId: Long): List<KrNote> {
        val db = open() ?: return emptyList()
        val result = mutableListOf<KrNote>()
        try {
            val cursor = db.rawQuery(
                "SELECT id, text, created_at, updated_at FROM KrNotes WHERE habit_id = ? ORDER BY created_at DESC, id DESC",
                arrayOf(habitId.toString())
            )
            cursor.use {
                while (it.moveToNext()) {
                    result.add(KrNote(it.getLong(0), it.getString(1), it.getLong(2), it.getLong(3)))
                }
            }
        } catch (_: Throwable) {
        } finally {
            db.close()
        }
        return result
    }

    fun add(habitId: Long, text: String): Long {
        val clean = text.trim()
        if (clean.isEmpty()) return -1
        val db = open() ?: return -1
        return try {
            val now = System.currentTimeMillis()
            db.execSQL(
                "INSERT INTO KrNotes(habit_id, text, created_at, updated_at) VALUES (?, ?, ?, ?)",
                arrayOf<Any>(habitId, clean, now, now)
            )
            db.rawQuery("SELECT last_insert_rowid()", null).use {
                if (it.moveToFirst()) it.getLong(0) else -1
            }
        } catch (_: Throwable) {
            -1
        } finally {
            db.close()
        }
    }

    fun update(id: Long, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val db = open() ?: return false
        return try {
            db.execSQL(
                "UPDATE KrNotes SET text = ?, updated_at = ? WHERE id = ?",
                arrayOf<Any>(clean, System.currentTimeMillis(), id)
            )
            true
        } catch (_: Throwable) {
            false
        } finally {
            db.close()
        }
    }

    fun delete(id: Long): Boolean {
        val db = open() ?: return false
        return try {
            db.execSQL("DELETE FROM KrNotes WHERE id = ?", arrayOf<Any>(id))
            true
        } catch (_: Throwable) {
            false
        } finally {
            db.close()
        }
    }
}
