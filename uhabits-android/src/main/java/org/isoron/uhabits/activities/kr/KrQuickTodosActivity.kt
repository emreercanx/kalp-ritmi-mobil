/*
 * Kalp Ritmi — hızlı yapılacaklar ekranı (etiketli kutular + görevler).
 */
package org.isoron.uhabits.activities.kr

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.isoron.platform.gui.toInt
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.buildToolbar
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.setupToolbar

class KrQuickTodosActivity : AppCompatActivity() {
    private val store by lazy { KrTodoStore(this) }
    private var currentCategory = "Genel"
    private lateinit var content: LinearLayout
    private lateinit var chips: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var input: EditText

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
            title = getString(R.string.kr_quick_todos),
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

        content.addView(label(getString(R.string.kr_boxes), bold = true, size = 15f))
        val hscroll = HorizontalScrollView(this)
        chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        hscroll.addView(chips)
        content.addView(hscroll)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        input = EditText(this)
        input.hint = getString(R.string.kr_new_todo_hint)
        input.setTextSize(15f)
        row.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val add = Button(this)
        add.text = getString(R.string.kr_add)
        add.isAllCaps = false
        row.addView(add)
        content.addView(row)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        content.addView(list)

        add.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            store.add(currentCategory, text)
            input.setText("")
            refresh()
        }
        refresh()
    }

    private fun refresh() {
        val categories = store.categories()
        if (!categories.contains(currentCategory)) currentCategory = categories.first()
        chips.removeAllViews()
        for (cat in categories) {
            val chip = TextView(this)
            chip.text = cat
            chip.textSize = 14f
            chip.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            chip.setBackgroundColor(if (cat == currentCategory) 0xFF1E88E5.toInt() else 0xFFDDDDDD.toInt())
            chip.setTextColor(if (cat == currentCategory) 0xFFFFFFFF.toInt() else 0xFF333333.toInt())
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = dp(8f)
            chips.addView(chip, lp)
            chip.setOnClickListener { currentCategory = cat; refresh() }
            chip.setOnLongClickListener {
                if (cat == "Genel") return@setOnLongClickListener true
                AlertDialog.Builder(this)
                    .setTitle(getString(R.string.kr_remove_box, cat))
                    .setPositiveButton(getString(R.string.delete)) { _, _ ->
                        store.removeCategory(cat)
                        refresh()
                    }
                    .setNegativeButton(getString(R.string.kr_cancel), null)
                    .show()
                true
            }
        }
        val addChip = TextView(this)
        addChip.text = "＋ " + getString(R.string.kr_new_box)
        addChip.textSize = 14f
        addChip.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        addChip.setBackgroundColor(0xFFEEEEEE.toInt())
        addChip.setTextColor(0xFF1E88E5.toInt())
        chips.addView(addChip)
        addChip.setOnClickListener { promptNewCategory() }

        list.removeAllViews()
        val todos = store.list(currentCategory)
        if (todos.isEmpty()) {
            list.addView(label(getString(R.string.kr_no_todo), size = 13f))
        }
        for (todo in todos) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val cb = CheckBox(this)
            cb.isChecked = todo.done
            cb.setOnCheckedChangeListener { _, checked -> store.toggle(todo.id, checked); refresh() }
            row.addView(cb)
            val tv = TextView(this)
            tv.text = todo.text
            tv.textSize = 15f
            if (todo.done) {
                tv.paintFlags = tv.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                tv.alpha = 0.5f
            }
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            tv.setOnClickListener {
                val edit = EditText(this)
                edit.setText(todo.text)
                AlertDialog.Builder(this)
                    .setTitle(getString(R.string.kr_edit_todo))
                    .setView(edit)
                    .setPositiveButton(getString(R.string.save)) { _, _ ->
                        store.updateText(todo.id, edit.text.toString())
                        refresh()
                    }
                    .setNegativeButton(getString(R.string.kr_cancel), null)
                    .show()
            }
            val del = TextView(this)
            del.text = "×"
            del.textSize = 20f
            del.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            del.setTextColor(0xFFE23673.toInt())
            row.addView(del)
            del.setOnClickListener { store.delete(todo.id); refresh() }
            list.addView(row)
        }
    }

    private fun promptNewCategory() {
        val edit = EditText(this)
        edit.hint = getString(R.string.kr_box_name)
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.kr_new_box))
            .setView(edit)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val name = edit.text.toString().trim()
                if (name.isNotEmpty() && store.addCategory(name)) {
                    currentCategory = name
                    refresh()
                }
            }
            .setNegativeButton(getString(R.string.kr_cancel), null)
            .show()
    }

    private fun label(text: String, bold: Boolean = false, size: Float = 13f): TextView {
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
