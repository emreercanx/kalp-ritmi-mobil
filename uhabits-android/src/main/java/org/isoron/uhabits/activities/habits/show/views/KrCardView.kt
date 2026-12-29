/*
 * Kalp Ritmi — detay ekranı özet/rozet kartı görünümü.
 */
package org.isoron.uhabits.activities.habits.show.views

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.isoron.platform.gui.toInt
import org.isoron.uhabits.R
import org.isoron.uhabits.core.ui.screens.habits.show.views.KrCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.KrRate
import org.isoron.uhabits.databinding.ShowHabitKrBinding

class KrCardView(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    private val binding = ShowHabitKrBinding.inflate(LayoutInflater.from(context), this)
    private var color: Int = 0
    private var habitId: Long? = null
    private val notesStore by lazy { KrNotesStore(context) }
    private var notesContainer: LinearLayout? = null

    fun setState(state: KrCardState) {
        color = state.theme.color(state.color).toInt()
        habitId = state.habitId
        binding.krTitle.setTextColor(color)
        val content = binding.krContent
        content.removeAllViews()

        // Seri özeti
        content.addView(line(
            "Güncel seri: ${state.currentStreak} gün · En uzun seri: ${state.bestStreak} gün",
            bold = true
        ))

        // Rozetler
        val badges = state.milestones.joinToString("  ") { m ->
            if (m.unlocked) "${m.emoji} ${m.label}" else "\uD83D\uDD12 ${m.label}"
        }
        val badgeView = line(badges)
        badgeView.textSize = 13f
        content.addView(badgeView)

        // 30 gün skoru
        content.addView(line(
            "30 gün skoru: " + (state.rate30?.let { "%$it" } ?: "—") +
                " (${state.done30}/${state.due30} gün)",
            bold = true
        ))

        // Özet satırları
        content.addView(line("Bu hafta: ${state.weekDone}/${state.weekDue} · Bu ay: ${state.monthDone}/${state.monthDue} · Tümü: ${state.allDone}/${state.allDue}"))

        // Bilgi satırları (bırakma, minimum, haftalık hedef, hızlı değer, mola)
        for (info in state.infoLines) {
            val tv = line(info)
            tv.setTextColor(context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary)).let {
                val c = it.getColor(0, 0xFF888888.toInt()); it.recycle(); c
            })
            content.addView(tv)
        }

        // Notlar
        content.addView(notesSection())

        // Aylık trend
        content.addView(sectionTitle("Son 6 ay"))
        content.addView(bars(state.monthTrend))

        // Haftanın günleri
        content.addView(sectionTitle("Haftanın günleri (son 8 hafta)"))
        content.addView(bars(state.weekdayTrend))

        postInvalidate()
    }

    private fun notesSection(): LinearLayout {
        val wrap = LinearLayout(context)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        wrap.addView(sectionTitle("Notlarım"))

        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        val input = EditText(context)
        input.hint = "Yeni not\u2026"
        input.textSize = 14f
        input.maxLines = 3
        val ilp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        input.layoutParams = ilp
        row.addView(input)

        val add = Button(context)
        add.text = "Ekle"
        add.textSize = 13f
        add.isAllCaps = false
        add.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        row.addView(add)
        wrap.addView(row)

        val list = LinearLayout(context)
        list.orientation = LinearLayout.VERTICAL
        list.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        notesContainer = list
        wrap.addView(list)

        add.setOnClickListener {
            val habit = habitId ?: return@setOnClickListener
            val text = input.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            notesStore.add(habit, text)
            input.setText("")
            refreshNotes()
        }
        refreshNotes()
        return wrap
    }

    private fun refreshNotes() {
        val container = notesContainer ?: return
        container.removeAllViews()
        val habit = habitId ?: return
        val notes = notesStore.list(habit)
        if (notes.isEmpty()) {
            val empty = TextView(context)
            empty.text = "Henüz not yok."
            empty.textSize = 12f
            empty.setTextColor(0xFF888888.toInt())
            container.addView(empty)
            return
        }
        for (note in notes) {
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            row.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

            val tv = TextView(context)
            tv.text = note.text
            tv.textSize = 14f
            tv.setTextColor(context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary)).let {
                val c = it.getColor(0, 0xFF333333.toInt()); it.recycle(); c
            })
            tv.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            tv.setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
            tv.setOnClickListener { editNote(note) }
            row.addView(tv)

            val del = TextView(context)
            del.text = "\u00D7"
            del.textSize = 18f
            del.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            del.setTextColor(color)
            del.setOnClickListener {
                notesStore.delete(note.id)
                refreshNotes()
            }
            row.addView(del)
            container.addView(row)
        }
    }

    private fun editNote(note: KrNote) {
        val input = EditText(context)
        input.setText(note.text)
        input.textSize = 14f
        input.maxLines = 5
        AlertDialog.Builder(context)
            .setTitle("Notu düzenle")
            .setView(input)
            .setPositiveButton("Kaydet") { _, _ ->
                notesStore.update(note.id, input.text.toString())
                refreshNotes()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun sectionTitle(text: String): TextView {
        val tv = TextView(context)
        tv.text = text
        tv.textSize = 13f
        tv.setTypeface(null, Typeface.BOLD)
        tv.setTextColor(color)
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(12f)
        lp.bottomMargin = dp(4f)
        tv.layoutParams = lp
        return tv
    }

    private fun line(text: String, bold: Boolean = false): TextView {
        val tv = TextView(context)
        tv.text = text
        tv.textSize = 14f
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        tv.setTextColor(context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary)).let {
            val c = it.getColor(0, 0xFF333333.toInt()); it.recycle(); c
        })
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(4f)
        tv.layoutParams = lp
        return tv
    }

    private fun bars(points: List<KrRate>): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.weightSum = points.size.toFloat()
        row.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        for (point in points) {
            val col = LinearLayout(context)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = android.view.Gravity.CENTER_HORIZONTAL
            val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            col.layoutParams = lp

            val value = TextView(context)
            value.text = point.rate?.let { "$it" } ?: "–"
            value.textSize = 11f
            value.gravity = android.view.Gravity.CENTER
            value.setTextColor(color)
            col.addView(value)

            val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
            bar.max = 100
            bar.progress = point.rate ?: 0
            bar.isIndeterminate = false
            val blp = LayoutParams(LayoutParams.MATCH_PARENT, dp(8f))
            blp.leftMargin = dp(4f)
            blp.rightMargin = dp(4f)
            bar.layoutParams = blp
            col.addView(bar)

            val label = TextView(context)
            label.text = point.label
            label.textSize = 11f
            label.gravity = android.view.Gravity.CENTER
            label.setTextColor(0xFF888888.toInt())
            col.addView(label)
            row.addView(col)
        }
        return row
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()
}
