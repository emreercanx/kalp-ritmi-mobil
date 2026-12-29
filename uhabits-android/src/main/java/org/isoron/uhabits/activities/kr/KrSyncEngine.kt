/*
 * Kalp Ritmi — Obsidian senkron motoru (iki yönlü) ve yedekleme yardımcıları.
 */
package org.isoron.uhabits.activities.kr

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.getToday
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.core.commands.CreateRepetitionCommand
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object KrSyncEngine {
    private const val PREFS = "kr_sync"
    private const val KEY_TREE = "tree"

    fun treeUri(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE, null)?.let { Uri.parse(it) }

    fun setTreeUri(context: Context, uri: Uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TREE, uri.toString()).apply()
    }

    private fun comp(context: Context) = (context.applicationContext as HabitsApplication).component

    private fun readText(context: Context, file: DocumentFile): String = try {
        context.contentResolver.openInputStream(file.uri)?.bufferedReader()?.use { it.readText() } ?: ""
    } catch (_: Throwable) { "" }

    private fun writeText(context: Context, file: DocumentFile, text: String): Boolean = try {
        context.contentResolver.openOutputStream(file.uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        true
    } catch (_: Throwable) { false }

    private fun ensureFile(parent: DocumentFile, mime: String, name: String): DocumentFile? =
        parent.findFile(name) ?: parent.createFile(mime, name)

    private fun paletteArgb(index: Int): Int {
        val colors = intArrayOf(
            0xFFE23673.toInt(), 0xFF8E24AA.toInt(), 0xFF3F51B5.toInt(), 0xFF1E88E5.toInt(),
            0xFF00ACC1.toInt(), 0xFF43A047.toInt(), 0xFF7CB342.toInt(), 0xFFFDD835.toInt(),
            0xFFFFB300.toInt(), 0xFFFB8C00.toInt(), 0xFFF4511E.toInt(), 0xFF6D4C41.toInt(),
            0xFF757575.toInt(), 0xFF546E7A.toInt(), 0xFFE53935.toInt(), 0xFFD81B60.toInt(),
            0xFF00897B.toInt(), 0xFF3949AB.toInt()
        )
        return colors[index.mod(colors.size)]
    }

    /** Uygulamadaki verileri seçili Obsidian klasörüne yazar. */
    fun export(context: Context): String {
        val uri = treeUri(context) ?: return "Klasör seçilmedi"
        return try {
            val tree = DocumentFile.fromTreeUri(context, uri) ?: return "Klasör açılamadı"
            val component = comp(context)
            val habits = component.habitList.toList()

            val defs = JSONArray()
            for (h in habits) {
                val o = JSONObject()
                o.put("id", h.uuid ?: h.id.toString())
                o.put("name", h.name)
                o.put("emoji", h.emoji)
                o.put("kind", if (h.isNumerical) "numeric" else if (h.krKind == "quit") "quit" else "check")
                o.put("cadence", "daily")
                o.put("unit", h.unit)
                if (h.targetValue > 0) o.put("target", h.targetValue)
                if (h.minimum > 0) o.put("minimum", h.minimum)
                if (h.quickValue > 0) o.put("quickValue", h.quickValue)
                if (h.weeklyGoal > 0) o.put("weeklyGoal", h.weeklyGoal)
                if (h.category.isNotBlank()) o.put("category", h.category)
                if (h.dayPart.isNotBlank()) o.put("dayPart", h.dayPart)
                if (h.pausedFrom.isNotBlank()) o.put("pausedFrom", h.pausedFrom)
                if (h.pausedUntil.isNotBlank()) o.put("pausedUntil", h.pausedUntil)
                if (h.scheduleDays != 0) o.put("scheduleDays", h.scheduleDays)
                if (h.stackAfter.isNotBlank()) o.put("stackAfter", h.stackAfter)
                if (h.isArchived) o.put("archived", true)
                o.put("color", String.format("#%06X", 0xFFFFFF and paletteArgb(h.color.paletteIndex)))
                defs.put(o)
            }
            val habitsFile = ensureFile(tree, "application/json", "habits.json") ?: return "habits.json yazılamadı"
            writeText(context, habitsFile, defs.toString(2))

            val logDir = tree.findFile("log") ?: tree.createDirectory("log") ?: return "log klasörü oluşturulamadı"
            val byHabitId = habits.associateBy { it.id }
            val byMonth = LinkedHashMap<String, StringBuilder>()
            val db = KrDb.open(context)
            if (db != null) {
                try {
                    db.rawQuery("SELECT habit, timestamp, value FROM Repetitions ORDER BY timestamp ASC", null).use { c ->
                        while (c.moveToNext()) {
                            val habit = byHabitId[c.getLong(0)] ?: continue
                            val ts = c.getLong(1)
                            val value = c.getInt(2)
                            val date = LocalDate.fromUnixTime(ts)
                            val ymd = String.format(Locale.US, "%04d-%02d-%02d", date.year, date.month, date.day)
                            val month = ymd.substring(0, 7)
                            val line = JSONObject()
                            line.put("h", habit.uuid ?: habit.id.toString())
                            line.put("d", ymd)
                            if (value == Entry.SKIP) {
                                line.put("v", 0)
                                line.put("s", "")
                            } else if (habit.isNumerical) {
                                line.put("v", value / 1000.0)
                            } else {
                                line.put("v", if (value == Entry.YES_MANUAL || value == Entry.YES_AUTO) 1 else 0)
                            }
                            line.put("ts", ts)
                            byMonth.getOrPut(month) { StringBuilder() }.append(line.toString()).append("\n")
                        }
                    }
                } catch (_: Throwable) {
                } finally { db.close() }
            }
            var count = 0
            for ((month, sb) in byMonth) {
                val file = ensureFile(logDir, "application/x-ndjson", "$month.ndjson") ?: continue
                // Aynı ay dosyasına tekrar tekrar eklemeyi önlemek için satırları (h,d) bazında birleştir
                val existing = readText(context, file)
                val merged = mergeNdjson(existing, sb.toString())
                writeText(context, file, merged)
                count++
            }
            "Kasaya aktarıldı: ${habits.size} alışkanlık, $count aylık kayıt dosyası"
        } catch (e: Throwable) {
            "Aktarım hatası: ${e.message}"
        }
    }

    private fun mergeNdjson(existing: String, incoming: String): String {
        val map = LinkedHashMap<String, String>()
        fun addAll(text: String) {
            for (line in text.split("\n")) {
                if (line.isBlank()) continue
                val o = try { JSONObject(line) } catch (_: Throwable) { continue }
                val key = o.optString("h", "") + "|" + o.optString("d", "")
                val prev = map[key]
                if (prev == null) {
                    map[key] = line
                } else {
                    val p = try { JSONObject(prev) } catch (_: Throwable) { null }
                    if (p == null || o.optLong("ts", 0) >= p.optLong("ts", 0)) map[key] = line
                }
            }
        }
        addAll(existing)
        addAll(incoming)
        return if (map.isEmpty()) "" else map.values.joinToString("\n") + "\n"
    }

    /** Seçili Obsidian klasöründeki verileri uygulamaya alır. */
    fun importAll(context: Context): String {
        val uri = treeUri(context) ?: return "Klasör seçilmedi"
        return try {
            val tree = DocumentFile.fromTreeUri(context, uri) ?: return "Klasör açılamadı"
            val component = comp(context)
            val list = component.habitList
            val habitsFile = tree.findFile("habits.json") ?: return "habits.json bulunamadı"
            val defs = JSONArray(readText(context, habitsFile))
            val byUuid = HashMap<String, Habit>()
            var changed = 0

            for (i in 0 until defs.length()) {
                val o = defs.optJSONObject(i) ?: continue
                val uuid = o.optString("id", "")
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                var habit = list.toList().firstOrNull { it.uuid == uuid } ?: list.toList().firstOrNull { it.name == name }
                val isNew = habit == null
                if (habit == null) {
                    val created = component.modelFactory.buildHabit()
                    created.uuid = if (uuid.isNotEmpty()) uuid else null
                    created.name = name
                    created.color = PaletteColor(17)
                    list.add(created)
                    habit = list.getById(created.id!!)
                }
                if (habit != null) {
                    val kind = o.optString("kind", "check")
                    val newType = if (kind == "numeric") HabitType.NUMERICAL else HabitType.YES_NO
                    val targetValue = o.optDouble("target", 0.0).let { if (it.isNaN()) 0.0 else it }
                    val same = !isNew &&
                        habit.name == name && habit.emoji == o.optString("emoji", "") &&
                        habit.type == newType && habit.krKind == (if (kind == "quit") "quit" else "") &&
                        habit.unit == o.optString("unit", "") && habit.targetValue == targetValue &&
                        habit.minimum == o.optDouble("minimum", 0.0).let { if (it.isNaN()) 0.0 else it } &&
                        habit.quickValue == o.optDouble("quickValue", 0.0).let { if (it.isNaN()) 0.0 else it } &&
                        habit.weeklyGoal == o.optDouble("weeklyGoal", 0.0).let { if (it.isNaN()) 0.0 else it } &&
                        habit.category == o.optString("category", "") &&
                        habit.dayPart == o.optString("dayPart", "") &&
                        habit.pausedFrom == o.optString("pausedFrom", "") &&
                        habit.pausedUntil == o.optString("pausedUntil", "") &&
                        habit.scheduleDays == o.optInt("scheduleDays", 0) &&
                        habit.stackAfter == o.optString("stackAfter", "") &&
                        habit.isArchived == o.optBoolean("archived", false)
                    if (!same) {
                        habit.name = name
                        habit.emoji = o.optString("emoji", "")
                        habit.type = newType
                        habit.krKind = if (kind == "quit") "quit" else ""
                        habit.unit = o.optString("unit", "")
                        habit.targetValue = targetValue
                        habit.minimum = o.optDouble("minimum", 0.0).let { if (it.isNaN()) 0.0 else it }
                        habit.quickValue = o.optDouble("quickValue", 0.0).let { if (it.isNaN()) 0.0 else it }
                        habit.weeklyGoal = o.optDouble("weeklyGoal", 0.0).let { if (it.isNaN()) 0.0 else it }
                        habit.category = o.optString("category", "")
                        habit.dayPart = o.optString("dayPart", "")
                        habit.pausedFrom = o.optString("pausedFrom", "")
                        habit.pausedUntil = o.optString("pausedUntil", "")
                        habit.scheduleDays = o.optInt("scheduleDays", 0)
                        habit.stackAfter = o.optString("stackAfter", "")
                        habit.isArchived = o.optBoolean("archived", false)
                        habit.recompute()
                        list.update(habit)
                        changed++
                    }
                    byUuid[habit.uuid ?: ""] = habit
                }
            }

            val logDir = tree.findFile("log")
            var applied = 0
            if (logDir != null && logDir.isDirectory) {
                val latest = HashMap<String, JSONObject>()
                for (f in logDir.listFiles()) {
                    val n = f.name ?: continue
                    if (!n.endsWith(".ndjson")) continue
                    for (line in readText(context, f).split("\n")) {
                        if (line.isBlank()) continue
                        val o = try { JSONObject(line) } catch (_: Throwable) { continue }
                        val h = o.optString("h", "")
                        val d = o.optString("d", "")
                        if (h.isEmpty() || !Regex("\\d{4}-\\d{2}-\\d{2}").matches(d)) continue
                        val key = "$h|$d"
                        val prev = latest[key]
                        if (prev == null || o.optLong("ts", 0) >= prev.optLong("ts", 0)) latest[key] = o
                    }
                }
                for ((key, o) in latest) {
                    val hUuid = key.substringBefore("|")
                    val ymd = key.substringAfter("|")
                    val habit = byUuid[hUuid] ?: list.toList().firstOrNull { (it.uuid ?: it.id.toString()) == hUuid } ?: continue
                    val parts = ymd.split("-")
                    val date = LocalDate(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                    val rawV = o.optDouble("v", 0.0)
                    val hasSkip = o.has("s")
                    val value = when {
                        hasSkip -> Entry.SKIP
                        habit.isNumerical -> Math.round(rawV * 1000).toInt()
                        rawV > 0 -> Entry.YES_MANUAL
                        else -> Entry.NO
                    }
                    val current = habit.originalEntries.get(date).value
                    if (current != value && value != Entry.UNKNOWN) {
                        component.commandRunner.run(CreateRepetitionCommand(list, habit, date, value, ""))
                        applied++
                    }
                }
            }
            "Kasadan alındı: ${defs.length()} tanım, $changed tanım güncellendi, $applied kayıt işlendi"
        } catch (e: Throwable) {
            "İçe aktarma hatası: ${e.message}"
        }
    }

    /** İki yönlü senkron: önce kasadan al, sonra kasaya yaz. */
    fun syncBoth(context: Context): String {
        if (treeUri(context) == null) return "Klasör seçilmedi"
        val imp = importAll(context)
        val exp = export(context)
        return "$imp · $exp"
    }

    fun exportJson(context: Context): String {
        val uri = treeUri(context) ?: return "Önce bir klasör seçin"
        return try {
            val folder = DocumentFile.fromTreeUri(context, uri) ?: return "Klasör açılamadı"
            val component = comp(context)
            val json = JSONObject()
            json.put("version", "1.0.0")
            json.put("exportedAt", System.currentTimeMillis())
            val arr = JSONArray()
            for (h in component.habitList.toList()) {
                val o = JSONObject()
                o.put("uuid", h.uuid ?: "")
                o.put("name", h.name)
                o.put("emoji", h.emoji)
                o.put("type", h.type.value)
                o.put("krKind", h.krKind)
                o.put("unit", h.unit)
                o.put("targetValue", h.targetValue)
                o.put("minimum", h.minimum)
                o.put("quickValue", h.quickValue)
                o.put("weeklyGoal", h.weeklyGoal)
                o.put("category", h.category)
                o.put("dayPart", h.dayPart)
                o.put("pausedFrom", h.pausedFrom)
                o.put("pausedUntil", h.pausedUntil)
                o.put("scheduleDays", h.scheduleDays)
                o.put("stackAfter", h.stackAfter)
                o.put("archived", h.isArchived)
                arr.put(o)
            }
            json.put("habits", arr)
            val name = "kalp-ritmi-yedek-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"
            val file = ensureFile(folder, "application/json", name) ?: return "Yedek yazılamadı"
            writeText(context, file, json.toString(2))
            "JSON yedeği kaydedildi: $name"
        } catch (e: Throwable) {
            "Yedekleme hatası: ${e.message}"
        }
    }

    fun exportCsv(context: Context): String {
        val uri = treeUri(context) ?: return "Önce bir klasör seçin"
        return try {
            val folder = DocumentFile.fromTreeUri(context, uri) ?: return "Klasör açılamadı"
            val component = comp(context)
            val sb = StringBuilder("Tarih,Alışkanlık,Tür,Değer,Birim\n")
            for (h in component.habitList.toList()) {
                for (e in h.originalEntries.getKnown()) {
                    if (e.value == Entry.UNKNOWN) continue
                    val ymd = String.format(Locale.US, "%04d-%02d-%02d", e.date.year, e.date.month, e.date.day)
                    val valText = when {
                        e.value == Entry.SKIP -> "Atlandı"
                        h.isNumerical -> (e.value / 1000.0).toString()
                        e.value >= Entry.YES_MANUAL -> "1"
                        else -> "0"
                    }
                    sb.append(ymd).append(",").append(h.name.replace(",", " ")).append(",")
                        .append(if (h.isNumerical) "sayısal" else "tik").append(",")
                        .append(valText).append(",").append(h.unit).append("\n")
                }
            }
            val name = "kalp-ritmi-kayitlar-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".csv"
            val file = ensureFile(folder, "text/csv", name) ?: return "CSV yazılamadı"
            writeText(context, file, "\uFEFF" + sb.toString())
            "CSV kaydedildi: $name"
        } catch (e: Throwable) {
            "CSV hatası: ${e.message}"
        }
    }
}
