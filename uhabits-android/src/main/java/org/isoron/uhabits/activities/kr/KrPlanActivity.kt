/*
 * Kalp Ritmi — Plan ekranı (aylık görünüm, tekrarlayan etkinlikler).
 */
package org.isoron.uhabits.activities.kr

import android.app.DatePickerDialog
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MenuItem
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.buildToolbar
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.setupToolbar
import java.util.Calendar
import java.util.Locale

class KrPlanActivity : AppCompatActivity() {
    private val store by lazy { KrPlanStore(this) }
    private var year = Calendar.getInstance().get(Calendar.YEAR)
    private var month = Calendar.getInstance().get(Calendar.MONTH) + 1
    private lateinit var list: LinearLayout
    private lateinit var title: TextView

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
            title = getString(R.string.kr_plan),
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

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER_VERTICAL
        val prev = Button(this)
        prev.text = "‹"
        prev.isAllCaps = false
        nav.addView(prev)
        title = TextView(this)
        title.textSize = 17f
        title.setTypeface(null, Typeface.BOLD)
        title.gravity = Gravity.CENTER
        nav.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val next = Button(this)
        next.text = "›"
        next.isAllCaps = false
        nav.addView(next)
        content.addView(nav)

        val add = Button(this)
        add.text = getString(R.string.kr_add_event)
        add.isAllCaps = false
        content.addView(add)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        content.addView(list)

        root.applyRootViewInsets()
        setContentView(root)

        prev.setOnClickListener {
            month--
            if (month < 1) { month = 12; year-- }
            refresh()
        }
        next.setOnClickListener {
            month++
            if (month > 12) { month = 1; year++ }
            refresh()
        }
        add.setOnClickListener { showEventDialog(null) }
        refresh()
    }

    private fun refresh() {
        title.text = "${krMonthName(month)} $year"
        list.removeAllViews()
        val events = store.list().filter { krEventOccursInMonth(it, year, month) }
            .sortedBy { it.date.substring(8, 10) }
        if (events.isEmpty()) {
            val tv = TextView(this)
            tv.text = getString(R.string.kr_no_events)
            tv.textSize = 13f
            tv.setTextColor(0xFF888888.toInt())
            tv.setPadding(0, dp(12f), 0, dp(4f))
            list.addView(tv)
            return
        }
        for (event in events) {
            val day = event.date.substring(8, 10).toIntOrNull() ?: 0
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(6f), 0, dp(6f))
            val dayView = TextView(this)
            dayView.text = "${krWeekdayName(year, month, day).take(3)} $day"
            dayView.textSize = 13f
            dayView.setTextColor(0xFF1E88E5.toInt())
            dayView.setPadding(0, 0, dp(10f), 0)
            row.addView(dayView)
            val tv = TextView(this)
            tv.text = if (event.recurring) "${event.title}  🔁" else event.title
            tv.textSize = 15f
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            tv.setOnClickListener { showEventDialog(event) }
            val del = TextView(this)
            del.text = "×"
            del.textSize = 20f
            del.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            del.setTextColor(0xFFE23673.toInt())
            row.addView(del)
            del.setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle(getString(R.string.kr_delete_event))
                    .setPositiveButton(getString(R.string.delete)) { _, _ ->
                        store.delete(event.id)
                        refresh()
                    }
                    .setNegativeButton(getString(R.string.kr_cancel), null)
                    .show()
            }
            list.addView(row)
        }
    }

    private fun showEventDialog(existing: KrPlanEvent?) {
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(dp(16f), dp(8f), dp(16f), dp(4f))
        val titleInput = EditText(this)
        titleInput.hint = getString(R.string.kr_event_title)
        titleInput.setText(existing?.title ?: "")
        wrap.addView(titleInput)

        var date = existing?.date ?: if (Calendar.getInstance().let { it.get(Calendar.YEAR) == year && it.get(Calendar.MONTH) + 1 == month }) {
            krYmd(year, month, Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
        } else {
            krYmd(year, month, 1)
        }
        val dateBtn = Button(this)
        dateBtn.isAllCaps = false
        dateBtn.text = date
        wrap.addView(dateBtn)
        val recurring = CheckBox(this)
        recurring.text = getString(R.string.kr_repeat_monthly)
        recurring.isChecked = existing?.recurring ?: false
        wrap.addView(recurring)

        dateBtn.setOnClickListener {
            val parts = date.split("-")
            val c = Calendar.getInstance()
            c.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            DatePickerDialog(this, { _, y, m, d ->
                date = krYmd(y, m + 1, d)
                dateBtn.text = date
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) getString(R.string.kr_add_event) else getString(R.string.kr_edit_event))
            .setView(wrap)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val t = titleInput.text.toString().trim()
                if (t.isEmpty()) return@setPositiveButton
                if (existing == null) store.add(t, date, recurring.isChecked)
                else store.update(existing.id, t, date, recurring.isChecked)
                refresh()
            }
            .setNegativeButton(getString(R.string.kr_cancel), null)
            .show()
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
