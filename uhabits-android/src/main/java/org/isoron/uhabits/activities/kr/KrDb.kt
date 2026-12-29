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

fun krYmd(year: Int, month: Int, day: Int): String =
    String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month, day)
