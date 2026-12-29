/*
 * Kalp Ritmi — yerel SQLite erişim yardımcıları (yapılacaklar, plan).
 */
package org.isoron.uhabits.activities.kr

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.isoron.uhabits.utils.DatabaseUtils

object KrDb {
    fun open(context: Context): SQLiteDatabase? {
        return try {
            val file = DatabaseUtils.getDatabaseFile(context)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        } catch (_: Throwable) {
            null
        }
    }
}

data class KrTodo(
    val id: Long,
    val category: String,
    val text: String,
    val done: Boolean,
    val position: Int
)

data class KrPlanEvent(
    val id: Long,
    val title: String,
    val date: String,
    val recurring: Boolean
)

class KrTodoStore(private val context: Context) {
    fun categories(): List<String> {
        val db = KrDb.open(context) ?: return listOf("Genel")
        val out = mutableListOf<String>()
        try {
            db.rawQuery("SELECT name FROM KrTodoCategories ORDER BY position, id", null).use {
                while (it.moveToNext()) out.add(it.getString(0))
            }
        } catch (_: Throwable) {
        } finally { db.close() }
        return if (out.isEmpty()) listOf("Genel") else out
    }

    fun addCategory(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("INSERT OR IGNORE INTO KrTodoCategories(name, position) VALUES (?, (SELECT COALESCE(MAX(position), 0) + 1 FROM KrTodoCategories))", arrayOf<Any>(clean))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun removeCategory(name: String): Boolean {
        if (name == "Genel") return false
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("DELETE FROM KrTodos WHERE category = ?", arrayOf<Any>(name))
            db.execSQL("DELETE FROM KrTodoCategories WHERE name = ?", arrayOf<Any>(name))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun list(category: String): List<KrTodo> {
        val db = KrDb.open(context) ?: return emptyList()
        val out = mutableListOf<KrTodo>()
        try {
            db.rawQuery(
                "SELECT id, category, text, done, position FROM KrTodos WHERE category = ? ORDER BY done ASC, position ASC, id ASC",
                arrayOf(category)
            ).use {
                while (it.moveToNext()) {
                    out.add(KrTodo(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3) != 0, it.getInt(4)))
                }
            }
        } catch (_: Throwable) {
        } finally { db.close() }
        return out
    }

    fun add(category: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("INSERT INTO KrTodoCategories(name, position) SELECT ?, 0 WHERE NOT EXISTS (SELECT 1 FROM KrTodoCategories WHERE name = ?)", arrayOf<Any>(category, category))
            db.execSQL(
                "INSERT INTO KrTodos(category, text, done, position, created_at) VALUES (?, ?, 0, (SELECT COALESCE(MAX(position), 0) + 1 FROM KrTodos WHERE category = ?), ?)",
                arrayOf<Any>(category, clean, category, System.currentTimeMillis())
            )
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun toggle(id: Long, done: Boolean): Boolean {
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("UPDATE KrTodos SET done = ? WHERE id = ?", arrayOf<Any>(if (done) 1 else 0, id))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun updateText(id: Long, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("UPDATE KrTodos SET text = ? WHERE id = ?", arrayOf<Any>(clean, id))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun delete(id: Long): Boolean {
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("DELETE FROM KrTodos WHERE id = ?", arrayOf<Any>(id))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }
}

class KrPlanStore(private val context: Context) {
    fun list(): List<KrPlanEvent> {
        val db = KrDb.open(context) ?: return emptyList()
        val out = mutableListOf<KrPlanEvent>()
        try {
            db.rawQuery("SELECT id, title, date, recurring FROM KrPlanEvents ORDER BY date ASC, id ASC", null).use {
                while (it.moveToNext()) {
                    out.add(KrPlanEvent(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3) != 0))
                }
            }
        } catch (_: Throwable) {
        } finally { db.close() }
        return out
    }

    fun add(title: String, date: String, recurring: Boolean): Boolean {
        val clean = title.trim()
        if (clean.isEmpty() || !Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) return false
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("INSERT INTO KrPlanEvents(title, date, recurring) VALUES (?, ?, ?)", arrayOf<Any>(clean, date, if (recurring) 1 else 0))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun update(id: Long, title: String, date: String, recurring: Boolean): Boolean {
        val clean = title.trim()
        if (clean.isEmpty() || !Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) return false
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("UPDATE KrPlanEvents SET title = ?, date = ?, recurring = ? WHERE id = ?", arrayOf<Any>(clean, date, if (recurring) 1 else 0, id))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }

    fun delete(id: Long): Boolean {
        val db = KrDb.open(context) ?: return false
        return try {
            db.execSQL("DELETE FROM KrPlanEvents WHERE id = ?", arrayOf<Any>(id))
            true
        } catch (_: Throwable) { false } finally { db.close() }
    }
}

fun krYmd(year: Int, month: Int, day: Int): String =
    String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month, day)

fun krEventOccursInMonth(event: KrPlanEvent, year: Int, month: Int): Boolean {
    val parts = event.date.split("-")
    if (parts.size != 3) return false
    val ey = parts[0].toIntOrNull() ?: return false
    val em = parts[1].toIntOrNull() ?: return false
    val ed = parts[2].toIntOrNull() ?: return false
    if (ey == year && em == month) return true
    if (!event.recurring) return false
    val maxDay = when (month) {
        4, 6, 9, 11 -> 30
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        else -> 31
    }
    return ed <= maxDay
}

private val KR_MONTHS = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
private val KR_WEEKDAYS = listOf("Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi")

fun krMonthName(month: Int): String = KR_MONTHS[(month - 1).coerceIn(0, 11)]
fun krWeekdayName(year: Int, month: Int, day: Int): String {
    val c = java.util.Calendar.getInstance()
    c.set(year, month - 1, day)
    return KR_WEEKDAYS[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
}
