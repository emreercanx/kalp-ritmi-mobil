/*
 * Kalp Ritmi — namaz vakitleri ve Hicri tarih ekranı.
 */
package org.isoron.uhabits.activities.kr

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.getToday
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.core.commands.CreateRepetitionCommand
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.buildToolbar
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.setupToolbar
import java.util.Calendar
import java.util.Locale

class KrPrayerActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("kr_prayer", MODE_PRIVATE) }
    private lateinit var content: LinearLayout
    private lateinit var citySpinner: Spinner
    private var location = KrLocations.cities[0]
    private var todayHabits: List<Habit> = emptyList()
    private val habitNames = mapOf(
        "sabah" to "Sabah namazı",
        "ogle" to "Öğle namazı",
        "ikindi" to "İkindi namazı",
        "aksam" to "Akşam namazı",
        "yatsi" to "Yatsı namazı"
    )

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
            title = getString(R.string.kr_prayer_title),
            color = PaletteColor(17),
            theme = root.currentTheme(),
            displayHomeAsUpEnabled = true
        )
        val scroll = ScrollView(this)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16f), dp(12f), dp(16f), dp(24f))
        scroll.addView(content)
        root.applyRootViewInsets()
        setContentView(root)

        citySpinner = Spinner(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, KrLocations.cities.map { it.name })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        citySpinner.adapter = adapter
        val savedCity = prefs.getString("city", "Ankara")
        val idx = KrLocations.cities.indexOfFirst { it.name == savedCity }.coerceAtLeast(0)
        citySpinner.setSelection(idx)
        location = KrLocations.cities[idx]
        content.addView(citySpinner)
        citySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                location = KrLocations.cities[position]
                prefs.edit().putString("city", location.name).apply()
                refresh()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        refresh()
    }

    private fun refresh() {
        content.removeAllViews()
        val component = (application as HabitsApplication).component
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)

        content.addView(label(getString(R.string.kr_hijri_today) + ": " + KrHijri.format(y, m, d), size = 16f, bold = true))
        val greg = String.format(Locale.US, "%02d.%02d.%04d", d, m, y)
        content.addView(label(greg + " · " + location.name, size = 13f))

        val slots = KrPrayerCalc.times(location, y, m, d)
        val next = KrPrayerCalc.nextSlot(slots)
        if (next != null) {
            val diff = (next.time.timeInMillis - System.currentTimeMillis()).coerceAtLeast(0)
            val mins = diff / 60000
            val h = mins / 60
            val mm = mins % 60
            content.addView(label("Sıradaki: ${next.label} ${KrPrayerCalc.format(next.time)}  (${if (h > 0) "${h} sa " else ""}$mm dk)", size = 15f, bold = true))
        }

        val today = getToday()
        todayHabits = component.habitList.toList()
        for (slot in slots) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(12f), 0, dp(12f))
            val name = TextView(this)
            name.text = slot.label
            name.textSize = 16f
            name.setTypeface(null, Typeface.BOLD)
            row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val time = TextView(this)
            time.text = KrPrayerCalc.format(slot.time)
            time.textSize = 16f
            row.addView(time)
            val habit = habitNames[slot.key]?.let { n -> todayHabits.firstOrNull { it.name == n && !it.isArchived } }
            val done = habit != null && habit.computedEntries.get(today).value == Entry.YES_MANUAL
            val mark = TextView(this)
            mark.text = if (done) "  ✓" else "  ○"
            mark.textSize = 18f
            mark.setTextColor(if (done) 0xFF2E7D32.toInt() else 0xFFAAAAAA.toInt())
            row.addView(mark)
            if (habitNames.containsKey(slot.key)) {
                row.setOnClickListener { togglePrayer(slot) }
            }
            content.addView(row)
        }
        content.addView(label("Vakte dokununca ilgili namaz alışkanlığı yoksa oluşturulur ve bugün işaretlenir. Vakitler cihazda yaklaşık olarak hesaplanır; resmî vakitler için Diyanet takvimini esas al.", size = 12f))
    }

    private fun togglePrayer(slot: KrPrayerSlot) {
        val name = habitNames[slot.key] ?: return
        val component = (application as HabitsApplication).component
        val today: LocalDate = getToday()
        val list = component.habitList
        var habit = list.toList().firstOrNull { it.name == name && !it.isArchived }
        if (habit == null) {
            val archived = list.toList().firstOrNull { it.name == name && it.isArchived }
            if (archived != null) {
                archived.isArchived = false
                list.update(archived)
                habit = archived
            } else {
                val created = component.modelFactory.buildHabit()
                created.name = name
                created.color = PaletteColor(17)
                created.type = org.isoron.uhabits.core.models.HabitType.YES_NO
                list.add(created)
                created.recompute()
                habit = list.getById(created.id!!)
            }
        }
        if (habit == null) return
        val done = habit.computedEntries.get(today).value == Entry.YES_MANUAL
        val value = if (done) Entry.NO else Entry.YES_MANUAL
        component.commandRunner.run(CreateRepetitionCommand(list, habit, today, value, ""))
        refresh()
    }

    private fun label(text: String, size: Float = 13f, bold: Boolean = false): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = size
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        tv.setTextColor(0xFF555555.toInt())
        tv.setPadding(0, dp(8f), 0, dp(4f))
        return tv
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
}
