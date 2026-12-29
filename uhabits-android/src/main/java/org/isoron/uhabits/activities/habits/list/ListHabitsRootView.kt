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

package org.isoron.uhabits.activities.habits.list

import android.content.Context
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.RelativeLayout
import me.tatarka.inject.annotations.Inject
import nl.dionsegijn.konfetti.xml.KonfettiView
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.views.ScrollableChart
import org.isoron.uhabits.activities.common.views.TaskProgressBar
import org.isoron.uhabits.activities.habits.list.views.EmptyListView
import org.isoron.uhabits.activities.habits.list.views.EmptyListViewState
import org.isoron.uhabits.activities.habits.list.views.EmptyMode
import org.isoron.uhabits.activities.habits.list.views.HabitCardListAdapter
import org.isoron.uhabits.activities.habits.list.views.HabitCardListView
import org.isoron.uhabits.activities.habits.list.views.HabitCardListViewFactory
import org.isoron.uhabits.activities.habits.list.views.HeaderState
import org.isoron.uhabits.activities.habits.list.views.HeaderView
import org.isoron.uhabits.activities.habits.list.views.HintView
import org.isoron.uhabits.core.models.ModelObservable
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.preferences.Preferences
import org.isoron.uhabits.core.tasks.TaskRunner
import org.isoron.uhabits.core.ui.screens.habits.list.HintPresenterFactory
import org.isoron.uhabits.core.utils.MidnightTimer
import org.isoron.uhabits.inject.ActivityContext
import org.isoron.uhabits.inject.ActivityScope
import org.isoron.uhabits.utils.addAtBottom
import org.isoron.uhabits.utils.addAtTop
import org.isoron.uhabits.utils.addBelow
import org.isoron.uhabits.utils.buildToolbar
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.dim
import org.isoron.uhabits.utils.dp
import org.isoron.uhabits.utils.setupToolbar
import org.isoron.uhabits.utils.sres
import kotlin.math.max
import kotlin.math.min

const val MAX_CHECKMARK_COUNT = 60

@Inject
@ActivityScope
class ListHabitsRootView(
    @ActivityContext context: Context,
    hintPresenterFactory: HintPresenterFactory,
    preferences: Preferences,
    midnightTimer: MidnightTimer,
    runner: TaskRunner,
    private val listAdapter: HabitCardListAdapter,
    habitCardListViewFactory: HabitCardListViewFactory
) : FrameLayout(context), ModelObservable.Listener {

    private val habitListForView: org.isoron.uhabits.core.models.HabitList
        get() = listAdapter.allHabitsForView()

    val listView: HabitCardListView = habitCardListViewFactory.create()
    val llEmpty = EmptyListView(context)
    val tbar = buildToolbar()
    val konfettiView = KonfettiView(context).apply {
        translationZ = 10f
    }
    val progressBar = TaskProgressBar(context, runner)
    val hintView: HintView
    val header = HeaderView(context, preferences, midnightTimer)

    init {
        val hints = resources.getStringArray(R.array.hints)
        hintView = HintView(context, hintPresenterFactory.create(hints))

        val rootView = RelativeLayout(context).apply {
            background = sres.getDrawable(R.attr.windowBackgroundColor)
            addAtTop(konfettiView)
            addAtTop(tbar)
            addBelow(header, tbar)
            addBelow(listView, header, height = MATCH_PARENT)
            addBelow(llEmpty, header, height = MATCH_PARENT)
            addBelow(progressBar, header) {
                it.topMargin = dp(-6.0f).toInt()
            }
            addAtBottom(hintView)
        }
        rootView.setupToolbar(
            toolbar = tbar,
            title = resources.getString(R.string.main_activity_title),
            color = PaletteColor(17),
            displayHomeAsUpEnabled = false,
            theme = currentTheme()
        )
        addView(rootView, MATCH_PARENT, MATCH_PARENT)
        listAdapter.setListView(listView)
        listView.onSwipeDays = { days -> applyDateShift(days) }
        var hDownX = 0f
        var hDownY = 0f
        var hDownTime = 0L
        var hSwiped = false
        header.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    hDownX = ev.x
                    hDownY = ev.y
                    hDownTime = System.currentTimeMillis()
                    hSwiped = false
                    false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - hDownX
                    val dy = ev.y - hDownY
                    if (!hSwiped && kotlin.math.abs(dx) > dp(40f) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f) {
                        hSwiped = true
                        val count = getCheckmarkCountForSwipe()
                        val days = (if (dx < 0) 1 else -1) * (if (count > 0) count else 7)
                        applyDateShift(days)
                    }
                    false
                }
                android.view.MotionEvent.ACTION_UP -> {
                    val dx = ev.x - hDownX
                    val dy = ev.y - hDownY
                    val elapsed = System.currentTimeMillis() - hDownTime
                    if (!hSwiped) {
                        if (kotlin.math.abs(dx) < dp(12f) && kotlin.math.abs(dy) < dp(12f)) {
                            if (elapsed > 650) resetToToday() else openDatePicker()
                        }
                    }
                    hSwiped = false
                    false
                }
                else -> false
            }
        }
    }

    override fun onModelChange() {
        updateEmptyView()
        updatePerfectDay()
    }

    var onRefreshRequested: (() -> Unit)? = null

    private fun getCheckmarkCountForSwipe(): Int = listView.checkmarkCount

    fun applyDateShift(days: Int) {
        org.isoron.uhabits.core.models.KrViewDate.shift(days)
        post { refreshViewForDate() }
    }

    fun refreshViewForDate() {
        listView.setDataOffset(0)
        header.reset()
        header.invalidate()
        val refresh = onRefreshRequested
        if (refresh != null) {
            refresh()
        } else {
            listAdapter.setState(
                org.isoron.uhabits.core.ui.screens.habits.list.ListHabitsPresenter.buildState(
                    allHabits = habitListForView,
                    filter = listAdapter.filter,
                    primaryOrder = listAdapter.primaryOrder,
                    secondaryOrder = listAdapter.secondaryOrder,
                    checkmarkCount = listView.checkmarkCount,
                    theme = currentTheme(),
                )
            )
        }
        updatePerfectDay()
    }

    fun openDatePicker() {
        val cal = java.util.Calendar.getInstance()
        val end = org.isoron.uhabits.core.models.KrViewDate.endDate()
        cal.set(end.year, end.month - 1, end.day)
        android.app.DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                org.isoron.uhabits.core.models.KrViewDate.setEndDate(
                    org.isoron.platform.time.LocalDate(year, month + 1, dayOfMonth)
                )
                post { refreshViewForDate() }
            },
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH),
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun resetToToday() {
        org.isoron.uhabits.core.models.KrViewDate.goToToday()
        post { refreshViewForDate() }
    }

    private fun updatePerfectDay() {
        val due = listAdapter.perfectDue()
        val done = listAdapter.perfectDone()
        val base = when {
            due == 0 -> resources.getString(R.string.kr_perfect_none)
            done >= due -> resources.getString(R.string.kr_perfect_day, done, due)
            else -> resources.getString(R.string.kr_today_progress, done, due)
        }
        val end = org.isoron.uhabits.core.models.KrViewDate.endDate()
        if (org.isoron.uhabits.core.models.KrViewDate.isToday()) {
            tbar.subtitle = base
        } else {
            val dateText = String.format(java.util.Locale.US, "%02d.%02d.%04d", end.day, end.month, end.year)
            tbar.subtitle = resources.getString(R.string.kr_viewing_date, dateText) + " · " + base
        }
    }

    private fun setupControllers() {
        header.setScrollController(
            object : ScrollableChart.ScrollController {
                override fun onDataOffsetChanged(newDataOffset: Int) {
                    listView.setDataOffset(newDataOffset)
                }
            }
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setupControllers()
        listAdapter.observable.addListener(this)
    }

    override fun onDetachedFromWindow() {
        listAdapter.observable.removeListener(this)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val count = getCheckmarkCount()
        header.setState(HeaderState(count, 0))
        listView.checkmarkCount = count
        super.onSizeChanged(w, h, oldw, oldh)
    }

    private fun getCheckmarkCount(): Int {
        val nameWidth = dim(R.dimen.habitNameWidth)
        val buttonWidth = dim(R.dimen.checkmarkWidth)
        val labelWidth = max((measuredWidth / 3).toFloat(), nameWidth)
        val buttonCount = ((measuredWidth - labelWidth) / buttonWidth).toInt()
        return min(MAX_CHECKMARK_COUNT, max(0, buttonCount))
    }

    private fun updateEmptyView() {
        val mode = if (listAdapter.itemCount == 0) {
            if (listAdapter.hasNoHabit()) {
                EmptyMode.EMPTY
            } else {
                EmptyMode.DONE
            }
        } else {
            EmptyMode.HIDDEN
        }
        llEmpty.setState(EmptyListViewState(mode))
    }
}
