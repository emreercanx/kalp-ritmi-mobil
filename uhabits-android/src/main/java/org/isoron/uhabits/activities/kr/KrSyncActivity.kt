/*
 * Kalp Ritmi — Obsidian senkronu, yedekleme ve dışa aktarma.
 */
package org.isoron.uhabits.activities.kr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.MenuItem
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.getToday
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.core.commands.CreateRepetitionCommand
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.buildToolbar
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.setupToolbar
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class KrSyncActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("kr_sync", MODE_PRIVATE) }
    private lateinit var status: TextView
    private lateinit var folderLabel: TextView
    private var treeUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val component = (application as HabitsApplication).component
        AndroidThemeSwitcher(this, component.preferences).apply()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.background = obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground)).let {
            val d = it.getDrawable(0); it.recycle(); d
        }
        val toolbar = root.buildToolbar()
        root.addView(toolbar)
        root.setupToolbar(
            toolbar = toolbar,
            title = getString(R.string.kr_sync_title),
            color = PaletteColor(17),
            theme = root.currentTheme(),
            displayHomeAsUpEnabled = true
        )
        val scroll = ScrollView(this)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16f), dp(12f), dp(16f), dp(24f))
        scroll.addView(content)
        root.applyRootViewInsets()
        setContentView(root)

        treeUri = prefs.getString("tree", null)?.let { Uri.parse(it) }
        folderLabel = TextView(this)
        folderLabel.textSize = 14f
        content.addView(folderLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })

        content.addView(button(R.string.kr_pick_folder) { pickFolder() })
        content.addView(button(R.string.kr_export_obsidian) { exportToObsidian() })
        content.addView(button(R.string.kr_import_obsidian) { importFromObsidian() })
        content.addView(button(R.string.kr_export_json) { exportJsonBackup() })
        content.addView(button(R.string.kr_export_csv) { exportCsv() })

        status = TextView(this)
        status.textSize = 13f
        status.setPadding(0, dp(12f), 0, 0)
        content.addView(status)

        val info = TextView(this)
        info.textSize = 12f
        info.setTextColor(0xFF888888.toInt())
        info.setPadding(0, dp(16f), 0, 0)
        info.text = getString(R.string.kr_sync_info)
        content.addView(info)
        updateFolderLabel()
    }

    private fun button(res: Int, action: () -> Unit): Button {
        val b = Button(this)
        b.text = getString(res)
        b.isAllCaps = false
        b.setOnClickListener { action() }
        return b
    }

    private fun updateFolderLabel() {
        val uri = treeUri
        folderLabel.text = if (uri == null) getString(R.string.kr_no_folder) else getString(R.string.kr_selected_folder) + ": " + (DocumentFile.fromTreeUri(this, uri)?.name ?: uri.toString())
    }

    private fun pickFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(intent, REQ_FOLDER)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FOLDER && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Throwable) {
            }
            prefs.edit().putString("tree", uri.toString()).apply()
            treeUri = uri
            updateFolderLabel()
            setStatus("Klasör seçildi.")
        }
    }

    private fun setStatus(text: String) {
        status.text = text
    }

    private fun component() = (application as HabitsApplication).component

    private fun readText(file: DocumentFile): String = try {
        contentResolver.openInputStream(file.uri)?.bufferedReader()?.use { it.readText() } ?: ""
    } catch (_: Throwable) {
        ""
    }

    private fun writeText(file: DocumentFile, text: String): Boolean = try {
        contentResolver.openOutputStream(file.uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        true
    } catch (_: Throwable) {
        false
    }

    private fun ensureFile(parent: DocumentFile, mime: String, name: String): DocumentFile? {
        return parent.findFile(name) ?: parent.createFile(mime, name)
    }

    private fun exportToObsidian() {
        val uri = treeUri ?: return setStatus(getString(R.string.kr_no_folder))
        try {
            val tree = DocumentFile.fromTreeUri(this, uri) ?: return setStatus("Klasör açılamadı.")
            val component = component()
            val habits = component.habitList.toList()

            // habits.json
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
                o.put("color", String.format("#%06X", 0xFFFFFF and paletteArgbe(h.color.paletteIndex)))
                defs.put(o)
            }
            val habitsFile = ensureFile(tree, "application/json", "habits.json") ?: return setStatus("habits.json yazılamadı.")
            writeText(habitsFile, defs.toString(2))

            // log/YYYY-MM.ndjson
            val logDir = tree.findFile("log") ?: tree.createDirectory("log") ?: return setStatus("log klasörü oluşturulamadı.")
            val db = KrDb.open(this)
            val byMonth = LinkedHashMap<String, StringBuilder>()
            if (db != null) {
                try {
                    db.rawQuery("SELECT habit, timestamp, value FROM Repetitions ORDER BY timestamp ASC", null).use { c ->
                        while (c.moveToNext()) {
                            val habitId = c.getLong(0)
                            val ts = c.getLong(1)
                            val value = c.getInt(2)
                            val habit = habits.firstOrNull { it.id == habitId } ?: continue
                            val date = LocalDate.fromUnixTime(ts)
                            val ymd = String.format(Locale.US, "%04d-%02d-%02d", date.year, date.month, date.day)
                            val month = ymd.substring(0, 7)
                            val line = JSONObject()
                            line.put("h", habit.uuid ?: habit.id.toString())
                            line.put("d", ymd)
                            val isNumeric = habit.isNumerical
                            if (value == Entry.SKIP) {
                                line.put("v", 0)
                                line.put("s", "")
                            } else if (isNumeric) {
                                line.put("v", value / 1000.0)
                            } else {
                                line.put("v", if (value == Entry.YES_MANUAL || value == Entry.YES_AUTO) 1 else 0)
                            }
                            line.put("ts", ts)
                            byMonth.getOrPut(month) { StringBuilder() }.append(line.toString()).append("\n")
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    db.close()
                }
            }
            var count = 0
            for ((month, sb) in byMonth) {
                val file = ensureFile(logDir, "application/x-ndjson", "$month.ndjson") ?: continue
                val existing = readText(file)
                val merged = if (existing.endsWith("\n") || existing.isEmpty()) existing + sb.toString() else existing + "\n" + sb.toString()
                writeText(file, merged)
                count++
            }
            setStatus("Obsidian'a aktarıldı: ${habits.size} alışkanlık, $count aylık kayıt dosyası.")
        } catch (e: Throwable) {
            setStatus("Aktarım hatası: ${e.message}")
        }
    }

    private fun importFromObsidian() {
        val uri = treeUri ?: return setStatus(getString(R.string.kr_no_folder))
        try {
            val tree = DocumentFile.fromTreeUri(this, uri) ?: return setStatus("Klasör açılamadı.")
            val component = component()
            val list = component.habitList
            val habitsFile = tree.findFile("habits.json") ?: return setStatus("habits.json bulunamadı.")
            val defs = JSONArray(readText(habitsFile))
            val byUuid = HashMap<String, Habit>()

            for (i in 0 until defs.length()) {
                val o = defs.optJSONObject(i) ?: continue
                val uuid = o.optString("id", "")
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                var habit = list.toList().firstOrNull { it.uuid == uuid } ?: list.toList().firstOrNull { it.name == name }
                if (habit == null) {
                    val created = component.modelFactory.buildHabit()
                    created.uuid = if (uuid.isNotEmpty()) uuid else null
                    created.name = name
                    created.color = PaletteColor(17)
                    list.add(created)
                    habit = list.getById(created.id!!)
                }
                if (habit != null) {
                    habit.name = name
                    habit.emoji = o.optString("emoji", "")
                    val kind = o.optString("kind", "check")
                    habit.type = if (kind == "numeric") HabitType.NUMERICAL else HabitType.YES_NO
                    habit.krKind = if (kind == "quit") "quit" else ""
                    if (o.has("unit")) habit.unit = o.optString("unit", "")
                    habit.targetValue = o.optDouble("target", 0.0).let { if (it.isNaN()) 0.0 else it }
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
                    for (line in readText(f).split("\n")) {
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
                val today = getToday()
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
            setStatus("Obsidian'dan alındı: ${defs.length()} alışkanlık tanımı, $applied kayıt güncellendi.")
        } catch (e: Throwable) {
            setStatus("İçe aktarma hatası: ${e.message}")
        }
    }

    private fun exportJsonBackup() {
        val uri = treeUri
        val folder = if (uri != null) DocumentFile.fromTreeUri(this, uri) else null
        try {
            val component = component()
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
            val text = json.toString(2)
            if (folder != null) {
                val file = ensureFile(folder, "application/json", name) ?: return setStatus("Yedek yazılamadı.")
                writeText(file, text)
                setStatus("JSON yedeği kaydedildi: $name")
            } else {
                setStatus("Önce bir klasör seçin.")
            }
        } catch (e: Throwable) {
            setStatus("Yedekleme hatası: ${e.message}")
        }
    }

    private fun exportCsv() {
        val uri = treeUri ?: return setStatus(getString(R.string.kr_no_folder))
        try {
            val folder = DocumentFile.fromTreeUri(this, uri) ?: return setStatus("Klasör açılamadı.")
            val component = component()
            val sb = StringBuilder("Tarih,Alışkanlık,Tür,Değer,Birim\n")
            for (h in component.habitList.toList()) {
                val entries = h.originalEntries.getKnown()
                for (e in entries) {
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
            val file = ensureFile(folder, "text/csv", name) ?: return setStatus("CSV yazılamadı.")
            writeText(file, "\uFEFF" + sb.toString())
            setStatus("CSV kaydedildi: $name")
        } catch (e: Throwable) {
            setStatus("CSV hatası: ${e.message}")
        }
    }

    private fun paletteArgbe(index: Int): Int {
        val colors = intArrayOf(
            0xFFE23673.toInt(), 0xFF8E24AA.toInt(), 0xFF3F51B5.toInt(), 0xFF1E88E5.toInt(),
            0xFF00ACC1.toInt(), 0xFF43A047.toInt(), 0xFF7CB342.toInt(), 0xFFFDD835.toInt(),
            0xFFFFB300.toInt(), 0xFFFB8C00.toInt(), 0xFFF4511E.toInt(), 0xFF6D4C41.toInt(),
            0xFF757575.toInt(), 0xFF546E7A.toInt(), 0xFFE53935.toInt(), 0xFFD81B60.toInt(),
            0xFF00897B.toInt(), 0xFF3949AB.toInt()
        )
        return colors[index.mod(colors.size)]
    }

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        private const val REQ_FOLDER = 501
    }
}
