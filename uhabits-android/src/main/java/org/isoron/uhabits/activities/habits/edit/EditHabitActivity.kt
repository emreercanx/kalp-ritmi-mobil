/*
 * Copyright (C) 2016-2025 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package org.isoron.uhabits.activities.habits.edit

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.content.res.Resources
import android.os.Bundle
import android.text.Html
import android.text.Spanned
import android.text.format.DateFormat
import android.view.View
import android.widget.ArrayAdapter
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.DialogFragment
import com.android.datetimepicker.time.RadialPickerLayout
import com.android.datetimepicker.time.TimePickerDialog
import org.isoron.platform.gui.toInt
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.activities.common.dialogs.ColorPickerDialogFactory
import org.isoron.uhabits.activities.common.dialogs.FrequencyPickerDialog
import org.isoron.uhabits.activities.common.dialogs.WeekdayPickerDialog
import org.isoron.uhabits.core.commands.CommandRunner
import org.isoron.uhabits.core.commands.CreateHabitCommand
import org.isoron.uhabits.core.commands.EditHabitCommand
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import org.isoron.uhabits.databinding.ActivityEditHabitBinding
import org.isoron.uhabits.utils.applyBottomInset
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.applyToolbarInsets
import org.isoron.uhabits.utils.dismissCurrentAndShow
import org.isoron.uhabits.utils.formatTime
import org.isoron.uhabits.utils.toFormattedString
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

fun formatFrequency(freqNum: Int, freqDen: Int, resources: Resources) = when {
    freqNum == 1 && (freqDen == 30 || freqDen == 31) -> resources.getString(R.string.every_month)
    freqDen == 30 || freqDen == 31 -> resources.getString(R.string.x_times_per_month, freqNum)
    freqNum == 1 && freqDen == 1 -> resources.getString(R.string.every_day)
    freqNum == 1 && freqDen == 7 -> resources.getString(R.string.every_week)
    freqNum == 1 && freqDen > 1 -> resources.getString(R.string.every_x_days, freqDen)
    freqDen == 7 -> resources.getString(R.string.x_times_per_week, freqNum)
    else -> resources.getString(R.string.x_times_per_y_days, freqNum, freqDen)
}

class EditHabitActivity : AppCompatActivity() {

    private lateinit var themeSwitcher: AndroidThemeSwitcher
    private lateinit var binding: ActivityEditHabitBinding
    private lateinit var commandRunner: CommandRunner

    var habitId = -1L
    lateinit var habitType: HabitType
    var unit = ""
    var color = PaletteColor(11)
    var androidColor = 0
    var freqNum = 1
    var freqDen = 1
    var reminderHour = -1
    var reminderMin = -1
    var reminderDays: WeekdayList = WeekdayList.EVERY_DAY
    var targetType = NumericalHabitType.AT_LEAST
    var emoji = ""
    var krKind = ""
    var minimum = 0.0
    var quickValue = 0.0
    var weeklyGoal = 0.0
    var pausedFrom = ""
    var pausedUntil = ""
    var dayPart = ""
    var stackAfter = ""
    var scheduleDays = WeekdayList(0)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        val component = (application as HabitsApplication).component
        themeSwitcher = AndroidThemeSwitcher(this, component.preferences)
        themeSwitcher.apply()

        binding = ActivityEditHabitBinding.inflate(layoutInflater)
        binding.root.applyRootViewInsets()
        binding.root.applyBottomInset()
        binding.toolbar.applyToolbarInsets()
        setContentView(binding.root)

        if (intent.hasExtra("habitId")) {
            binding.toolbar.title = getString(R.string.edit_habit)
            habitId = intent.getLongExtra("habitId", -1)
            val habit = component.habitList.getById(habitId)!!
            habitType = habit.type
            color = habit.color
            freqNum = habit.frequency.numerator
            freqDen = habit.frequency.denominator
            targetType = habit.targetType
            habit.reminder?.let {
                reminderHour = it.hour
                reminderMin = it.minute
                reminderDays = it.days
            }
            binding.nameInput.setText(habit.name)
            binding.questionInput.setText(habit.question)
            binding.notesInput.setText(habit.description)
            binding.categoryInput.setText(habit.category)
            binding.unitInput.setText(habit.unit)
            binding.targetInput.setText(habit.targetValue.toString())
            emoji = habit.emoji
            krKind = habit.krKind
            minimum = habit.minimum
            quickValue = habit.quickValue
            weeklyGoal = habit.weeklyGoal
            pausedFrom = habit.pausedFrom
            pausedUntil = habit.pausedUntil
            dayPart = habit.dayPart
            stackAfter = habit.stackAfter
            scheduleDays = WeekdayList(habit.scheduleDays)
            binding.emojiInput.setText(habit.emoji)
            binding.quitCheckbox.isChecked = habit.krKind == "quit"
            if (habit.minimum > 0) binding.minimumInput.setText(habit.minimum.toString())
            if (habit.quickValue > 0) binding.quickValueInput.setText(habit.quickValue.toString())
            if (habit.weeklyGoal > 0) binding.weeklyGoalInput.setText(habit.weeklyGoal.toString())
        } else {
            habitType = HabitType.fromInt(intent.getIntExtra("habitType", HabitType.YES_NO.value))
        }

        if (state != null) {
            habitId = state.getLong("habitId")
            habitType = HabitType.fromInt(state.getInt("habitType"))
            color = PaletteColor(state.getInt("paletteColor"))
            freqNum = state.getInt("freqNum")
            freqDen = state.getInt("freqDen")
            reminderHour = state.getInt("reminderHour")
            reminderMin = state.getInt("reminderMin")
            reminderDays = WeekdayList(state.getInt("reminderDays"))
            emoji = state.getString("emoji", "")
            krKind = state.getString("krKind", "")
            minimum = state.getDouble("minimum", 0.0)
            quickValue = state.getDouble("quickValue", 0.0)
            weeklyGoal = state.getDouble("weeklyGoal", 0.0)
            pausedFrom = state.getString("pausedFrom", "")
            pausedUntil = state.getString("pausedUntil", "")
            dayPart = state.getString("dayPart", "")
            stackAfter = state.getString("stackAfter", "")
            scheduleDays = WeekdayList(state.getInt("scheduleDays", 0))
            binding.emojiInput.setText(emoji)
            binding.quitCheckbox.isChecked = krKind == "quit"
            if (minimum > 0) binding.minimumInput.setText(minimum.toString())
            if (quickValue > 0) binding.quickValueInput.setText(quickValue.toString())
            if (weeklyGoal > 0) binding.weeklyGoalInput.setText(weeklyGoal.toString())
        }

        updateColors()

        when (habitType) {
            HabitType.YES_NO -> {
                binding.unitOuterBox.visibility = View.GONE
                binding.targetOuterBox.visibility = View.GONE
                binding.targetTypeOuterBox.visibility = View.GONE
                binding.minimumRow.visibility = View.GONE
            }
            HabitType.NUMERICAL -> {
                binding.nameInput.hint = getString(R.string.measurable_short_example)
                binding.questionInput.hint = getString(R.string.measurable_question_example)
                binding.frequencyOuterBox.visibility = View.GONE
            }
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.elevation = 10.0f

        val colorPickerDialogFactory = ColorPickerDialogFactory(this)
        binding.colorButton.setOnClickListener {
            val picker = colorPickerDialogFactory.create(color, themeSwitcher.currentTheme)
            picker.setListener { paletteColor ->
                this.color = paletteColor
                updateColors()
            }
            picker.dismissCurrentAndShow(supportFragmentManager, "colorPicker")
        }

        populateFrequency()
        binding.booleanFrequencyPicker.setOnClickListener {
            val picker = FrequencyPickerDialog(freqNum, freqDen)
            picker.onFrequencyPicked = { num, den ->
                freqNum = num
                freqDen = den
                populateFrequency()
            }
            picker.dismissCurrentAndShow(supportFragmentManager, "frequencyPicker")
        }

        populateTargetType()
        binding.targetTypePicker.setOnClickListener {
            val builder = AlertDialog.Builder(this)
            val arrayAdapter = ArrayAdapter<String>(this, android.R.layout.select_dialog_item)
            arrayAdapter.add(getString(R.string.target_type_at_least))
            arrayAdapter.add(getString(R.string.target_type_at_most))
            builder.setAdapter(arrayAdapter) { dialog, which ->
                targetType = when (which) {
                    0 -> NumericalHabitType.AT_LEAST
                    else -> NumericalHabitType.AT_MOST
                }
                populateTargetType()
                dialog.dismiss()
            }
            val dialog = builder.create()
            dialog.dismissCurrentAndShow()
        }

        binding.numericalFrequencyPicker.setOnClickListener {
            val builder = AlertDialog.Builder(this)
            val arrayAdapter = ArrayAdapter<String>(this, android.R.layout.select_dialog_item)
            arrayAdapter.add(getString(R.string.every_day))
            arrayAdapter.add(getString(R.string.every_week))
            arrayAdapter.add(getString(R.string.every_month))
            builder.setAdapter(arrayAdapter) { dialog, which ->
                freqDen = when (which) {
                    1 -> 7
                    2 -> 30
                    else -> 1
                }
                populateFrequency()
                dialog.dismiss()
            }
            builder.show()
        }

        populateReminder()
        binding.reminderTimePicker.setOnClickListener {
            val currentHour = if (reminderHour >= 0) reminderHour else 8
            val currentMin = if (reminderMin >= 0) reminderMin else 0
            val is24HourMode = DateFormat.is24HourFormat(this)
            val dialog = TimePickerDialog.newInstance(
                object : TimePickerDialog.OnTimeSetListener {
                    override fun onTimeSet(view: RadialPickerLayout?, hourOfDay: Int, minute: Int) {
                        reminderHour = hourOfDay
                        reminderMin = minute
                        populateReminder()
                    }

                    override fun onTimeCleared(view: RadialPickerLayout?) {
                        reminderHour = -1
                        reminderMin = -1
                        reminderDays = WeekdayList.EVERY_DAY
                        populateReminder()
                    }
                },
                currentHour,
                currentMin,
                is24HourMode,
                androidColor
            )
            dialog.dismissCurrentAndShow(supportFragmentManager, "timePicker")
        }

        binding.reminderDatePicker.setOnClickListener {
            val dialog = WeekdayPickerDialog()

            dialog.setListener { days: WeekdayList ->
                reminderDays = days
                if (reminderDays.isEmpty) reminderDays = WeekdayList.EVERY_DAY
                populateReminder()
            }
            dialog.setSelectedDays(reminderDays)
            dialog.dismissCurrentAndShow(supportFragmentManager, "dayPicker")
        }

        populateDayPart()
        binding.dayPartPicker.setOnClickListener {
            val labels = arrayOf(
                getString(R.string.kr_day_anytime),
                getString(R.string.kr_day_morning),
                getString(R.string.kr_day_afternoon),
                getString(R.string.kr_day_evening)
            )
            val values = arrayOf("", "morning", "afternoon", "evening")
            val builder = AlertDialog.Builder(this)
            builder.setSingleChoiceItems(labels, values.indexOf(dayPart)) { dialog, which ->
                dayPart = values[which]
                populateDayPart()
                dialog.dismiss()
            }
            builder.show()
        }

        populateStackAfter()
        binding.stackAfterPicker.setOnClickListener {
            val labels = mutableListOf(getString(R.string.kr_stack_none))
            val uuids = mutableListOf("")
            for (h in component.habitList) {
                if (h.id == habitId || h.uuid == null) continue
                val prefix = if (h.emoji.isNotEmpty()) "${h.emoji} " else ""
                labels.add(prefix + h.name)
                uuids.add(h.uuid!!)
            }
            val builder = AlertDialog.Builder(this)
            builder.setSingleChoiceItems(labels.toTypedArray(), uuids.indexOf(stackAfter)) { dialog, which ->
                stackAfter = uuids[which]
                populateStackAfter()
                dialog.dismiss()
            }
            builder.show()
        }

        populateScheduleDays()
        binding.scheduleDaysPicker.setOnClickListener {
            val dialog = WeekdayPickerDialog()
            dialog.setListener { days: WeekdayList ->
                scheduleDays = if (days.isEmpty) WeekdayList(0) else days
                populateScheduleDays()
            }
            dialog.setSelectedDays(if (scheduleDays.isEmpty) WeekdayList.EVERY_DAY else scheduleDays)
            dialog.dismissCurrentAndShow(supportFragmentManager, "scheduleDayPicker")
        }

        populatePause()
        binding.pausedFromPicker.setOnClickListener { pickPauseDate(true) }
        binding.pausedUntilPicker.setOnClickListener { pickPauseDate(false) }
        binding.pauseClearButton.setOnClickListener {
            pausedFrom = ""
            pausedUntil = ""
            populatePause()
        }

        binding.buttonSave.setOnClickListener {
            if (validate()) save()
        }

        for (fragment in supportFragmentManager.fragments) {
            (fragment as DialogFragment).dismiss()
        }
    }

    private fun save() {
        val component = (application as HabitsApplication).component
        val habit = component.modelFactory.buildHabit()

        var original: Habit? = null
        if (habitId >= 0) {
            original = component.habitList.getById(habitId)!!
            habit.copyFrom(original)
        }

        habit.name = binding.nameInput.text.trim().toString()
        habit.question = binding.questionInput.text.trim().toString()
        habit.description = binding.notesInput.text.trim().toString()
        habit.category = binding.categoryInput.text.trim().toString()
        habit.color = color
        if (reminderHour >= 0) {
            habit.reminder = Reminder(reminderHour, reminderMin, reminderDays)
        } else {
            habit.reminder = null
        }

        habit.frequency = Frequency(freqNum, freqDen)
        if (habitType == HabitType.NUMERICAL) {
            habit.targetValue = binding.targetInput.text.toString().toDouble()
            habit.targetType = targetType
            habit.unit = binding.unitInput.text.trim().toString()
        }
        habit.type = habitType
        habit.emoji = binding.emojiInput.text.trim().toString()
        habit.krKind = if (binding.quitCheckbox.isChecked) "quit" else ""
        habit.minimum = binding.minimumInput.text.toString().toDoubleOrNull() ?: 0.0
        habit.quickValue = binding.quickValueInput.text.toString().toDoubleOrNull() ?: 0.0
        habit.weeklyGoal = binding.weeklyGoalInput.text.toString().toDoubleOrNull() ?: 0.0
        habit.pausedFrom = pausedFrom
        habit.pausedUntil = pausedUntil
        habit.dayPart = dayPart
        habit.stackAfter = stackAfter
        habit.scheduleDays = if (scheduleDays.isEmpty) 0 else scheduleDays.toInteger()

        val command = if (habitId >= 0) {
            EditHabitCommand(
                component.habitList,
                habitId,
                habit
            )
        } else {
            CreateHabitCommand(
                component.modelFactory,
                component.habitList,
                habit
            )
        }
        component.commandRunner.run(command)
        finish()
    }

    private fun validate(): Boolean {
        var isValid = true
        if (binding.nameInput.text.isEmpty()) {
            binding.nameInput.error = getFormattedValidationError(R.string.validation_cannot_be_blank)
            isValid = false
        }
        if (habitType == HabitType.NUMERICAL) {
            if (binding.targetInput.text.isEmpty()) {
                binding.targetInput.error = getString(R.string.validation_cannot_be_blank)
                isValid = false
            }
        }
        return isValid
    }

    private fun populateReminder() {
        if (reminderHour < 0) {
            binding.reminderTimePicker.text = getString(R.string.reminder_off)
            binding.reminderDatePicker.visibility = View.GONE
            binding.reminderDivider.visibility = View.GONE
        } else {
            val time = formatTime(this, reminderHour, reminderMin)
            binding.reminderTimePicker.text = time
            binding.reminderDatePicker.visibility = View.VISIBLE
            binding.reminderDivider.visibility = View.VISIBLE
            binding.reminderDatePicker.text = reminderDays.toFormattedString(this)
        }
    }

    @SuppressLint("StringFormatMatches")
    private fun populateFrequency() {
        binding.booleanFrequencyPicker.text = formatFrequency(freqNum, freqDen, resources)
        binding.numericalFrequencyPicker.text = when (freqDen) {
            1 -> getString(R.string.every_day)
            7 -> getString(R.string.every_week)
            30 -> getString(R.string.every_month)
            else -> "$freqNum/$freqDen"
        }
    }

    private fun populateTargetType() {
        binding.targetTypePicker.text = when (targetType) {
            NumericalHabitType.AT_MOST -> getString(R.string.target_type_at_most)
            else -> getString(R.string.target_type_at_least)
        }
    }

    private fun populateDayPart() {
        binding.dayPartPicker.text = when (dayPart) {
            "morning" -> getString(R.string.kr_day_morning)
            "afternoon" -> getString(R.string.kr_day_afternoon)
            "evening" -> getString(R.string.kr_day_evening)
            else -> getString(R.string.kr_day_anytime)
        }
    }

    private fun populateStackAfter() {
        var label: String? = null
        if (stackAfter.isNotEmpty()) {
            val component = (application as HabitsApplication).component
            val other = component.habitList.getByUUID(stackAfter)
            if (other != null) {
                val prefix = if (other.emoji.isNotEmpty()) "${other.emoji} " else ""
                label = prefix + other.name
            }
        }
        binding.stackAfterPicker.text = label ?: getString(R.string.kr_stack_none)
    }

    private fun populateScheduleDays() {
        binding.scheduleDaysPicker.text = if (scheduleDays.isEmpty) {
            getString(R.string.every_day)
        } else {
            scheduleDays.toFormattedString(this)
        }
    }

    private fun populatePause() {
        binding.pausedFromPicker.text = pausedFrom.ifEmpty { getString(R.string.kr_pause_none) }
        binding.pausedUntilPicker.text = pausedUntil.ifEmpty { getString(R.string.kr_pause_none) }
        binding.pauseClearButton.visibility =
            if (pausedFrom.isNotEmpty() || pausedUntil.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun pickPauseDate(isFrom: Boolean) {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val current = if (isFrom) pausedFrom else pausedUntil
        val calendar = Calendar.getInstance()
        try {
            if (current.isNotEmpty()) calendar.time = format.parse(current)!!
        } catch (_: Exception) {
        }
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val picked = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                if (isFrom) pausedFrom = picked else pausedUntil = picked
                populatePause()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun updateColors() {
        androidColor = themeSwitcher.currentTheme.color(color).toInt()
        binding.colorButton.backgroundTintList = ColorStateList.valueOf(androidColor)
        if (!themeSwitcher.isNightMode) {
            window.statusBarColor = androidColor
            binding.toolbar.setBackgroundColor(androidColor)
        }
    }

    private fun getFormattedValidationError(@StringRes resId: Int): Spanned {
        val html = "<font color=#FFFFFF>${getString(resId)}</font>"
        return Html.fromHtml(html)
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        with(state) {
            putLong("habitId", habitId)
            putInt("habitType", habitType.value)
            putInt("paletteColor", color.paletteIndex)
            putInt("androidColor", androidColor)
            putInt("freqNum", freqNum)
            putInt("freqDen", freqDen)
            putInt("reminderHour", reminderHour)
            putInt("reminderMin", reminderMin)
            putInt("reminderDays", reminderDays.toInteger())
            putString("emoji", emoji)
            putString("krKind", krKind)
            putDouble("minimum", minimum)
            putDouble("quickValue", quickValue)
            putDouble("weeklyGoal", weeklyGoal)
            putString("pausedFrom", pausedFrom)
            putString("pausedUntil", pausedUntil)
            putString("dayPart", dayPart)
            putString("stackAfter", stackAfter)
            putInt("scheduleDays", if (scheduleDays.isEmpty) 0 else scheduleDays.toInteger())
        }
    }
}
