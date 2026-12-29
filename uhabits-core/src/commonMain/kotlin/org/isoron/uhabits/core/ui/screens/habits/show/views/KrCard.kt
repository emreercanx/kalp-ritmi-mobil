/*
 * Kalp Ritmi — detay ekranı özet/rozet kartı.
 */
package org.isoron.uhabits.core.ui.screens.habits.show.views

import org.isoron.platform.time.DayOfWeek
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.getToday
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Streak
import org.isoron.uhabits.core.ui.views.Theme

data class KrMilestone(
    val days: Int,
    val label: String,
    val emoji: String,
    val unlocked: Boolean
)

data class KrRate(
    val label: String,
    val rate: Int?
)

data class KrCardState(
    val habitId: Long? = null,
    val color: PaletteColor,
    val milestones: List<KrMilestone>,
    val currentStreak: Int,
    val bestStreak: Int,
    val rate30: Int?,
    val done30: Int,
    val due30: Int,
    val weekDone: Int,
    val weekDue: Int,
    val monthDone: Int,
    val monthDue: Int,
    val allDone: Int,
    val allDue: Int,
    val monthTrend: List<KrRate>,
    val weekdayTrend: List<KrRate>,
    val infoLines: List<String>,
    val theme: Theme
)

object KrCardPresenter {
    private val MILESTONES = listOf(
        Triple(7, "1 Hafta", "\uD83D\uDD25"),
        Triple(14, "2 Hafta", "\u26A1"),
        Triple(21, "21 Gün", "\uD83C\uDFAF"),
        Triple(30, "1 Ay", "\uD83E\uDD49"),
        Triple(60, "2 Ay", "\uD83E\uDD48"),
        Triple(100, "100 Gün", "\uD83E\uDD47"),
        Triple(365, "1 Yıl", "\uD83D\uDC51")
    )

    private fun due(entry: Entry): Boolean =
        entry.value != Entry.UNKNOWN && entry.value != Entry.SKIP

    private fun stats(habit: Habit, from: LocalDate, to: LocalDate): Pair<Int, Int> {
        if (from.isNewerThan(to)) return 0 to 0
        var done = 0
        var dueCount = 0
        for (entry in habit.computedEntries.getByInterval(from, to)) {
            if (!due(entry)) continue
            dueCount++
            if (entry.completed) done++
        }
        return done to dueCount
    }

    private fun rate(done: Int, due: Int): Int? =
        if (due > 0) Math.round(done * 100.0 / due).toInt() else null

    private fun currentStreak(habit: Habit, today: LocalDate): Int {
        var count = 0
        var date = today
        val oldest = habit.computedEntries.getKnown().lastOrNull()?.date ?: return 0
        // Bugün henüz yapılmadıysa dünden başlayarak seriyi koru
        val todayEntry = habit.computedEntries.get(today)
        if (due(todayEntry) && !todayEntry.completed) {
            date = today.minus(1)
        }
        while (!date.isOlderThan(oldest)) {
            val entry = habit.computedEntries.get(date)
            if (!due(entry)) {
                date = date.minus(1)
                continue
            }
            if (entry.completed) {
                count++
                date = date.minus(1)
            } else {
                break
            }
        }
        return count
    }

    private fun monthStart(date: LocalDate): LocalDate = LocalDate(date.year, date.month, 1)

    private fun prevMonthStart(monthStart: LocalDate): LocalDate = monthStart.minus(1).let { monthStart(it) }

    private fun monthEnd(start: LocalDate): LocalDate {
        val next = start.plus(31).let { monthStart(it) }
        return next.minus(1)
    }

    private val MONTHS_TR = listOf(
        "Oca", "Şub", "Mar", "Nis", "May", "Haz",
        "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara"
    )

    private val WEEKDAYS_TR = listOf("Paz", "Pzt", "Sal", "Çar", "Per", "Cum", "Cmt")

    fun buildState(habit: Habit, theme: Theme): KrCardState {
        val today = getToday()
        val best = habit.streaks.getBest(1).firstOrNull()?.length ?: 0
        val current = maxOf(currentStreak(habit, today), 0)
        val milestones = MILESTONES.map { (days, label, emoji) ->
            KrMilestone(days, label, emoji, best >= days)
        }

        val from30 = today.minus(29)
        val (done30, due30) = stats(habit, from30, today)

        val weekFrom = today.startOfWeek(DayOfWeek.MONDAY)
        val (weekDone, weekDue) = stats(habit, weekFrom, today)

        val monthFrom = monthStart(today)
        val (monthDone, monthDue) = stats(habit, monthFrom, today)

        val oldest = habit.computedEntries.getKnown().lastOrNull()?.date ?: today
        val (allDone, allDue) = stats(habit, oldest, today)

        // Son 6 ay trendi (eskiden yeniye)
        val monthStarts = mutableListOf<LocalDate>()
        var cursor = monthFrom
        repeat(6) {
            monthStarts.add(cursor)
            cursor = prevMonthStart(cursor)
        }
        monthStarts.reverse()
        val monthTrend = monthStarts.map { start ->
            val end = minOf(monthEnd(start), today)
            val (d, n) = stats(habit, start, end)
            KrRate(MONTHS_TR[start.month - 1], rate(d, n))
        }

        // Son 8 haftanın haftanın günleri dağılımı
        val weekdayDone = IntArray(7)
        val weekdayDue = IntArray(7)
        val trendFrom = today.minus(55)
        for (entry in habit.computedEntries.getByInterval(trendFrom, today)) {
            if (!due(entry)) continue
            val idx = entry.date.dayOfWeek.daysSinceSunday
            weekdayDue[idx]++
            if (entry.completed) weekdayDone[idx]++
        }
        val weekdayTrend = (0..6).map { idx ->
            KrRate(WEEKDAYS_TR[idx], rate(weekdayDone[idx], weekdayDue[idx]))
        }
        // Pazartesi başlangıca göre sırala (Pzt..Paz)
        val weekdayOrdered = (0..6).map { offset ->
            val idx = (offset + 1) % 7
            weekdayTrend[idx]
        }

        val info = mutableListOf<String>()
        if (habit.krKind == "quit") info.add("Bırakma alışkanlığı")
        if (habit.minimum > 0.0) info.add("Minimum sürüm: ${trimNumber(habit.minimum)}")
        if (habit.weeklyGoal > 0.0) {
            val (wd, _) = stats(habit, weekFrom, today)
            info.add("Haftalık hedef: $wd / ${trimNumber(habit.weeklyGoal)}")
        }
        if (habit.quickValue > 0.0) info.add("Hızlı değer: +${trimNumber(habit.quickValue)}")
        if (habit.pausedFrom.isNotEmpty() && habit.pausedUntil.isNotEmpty()) {
            info.add("Mola: ${habit.pausedFrom} → ${habit.pausedUntil}")
        }

        return KrCardState(
            habitId = habit.id,
            color = habit.color,
            milestones = milestones,
            currentStreak = current,
            bestStreak = best,
            rate30 = rate(done30, due30),
            done30 = done30,
            due30 = due30,
            weekDone = weekDone,
            weekDue = weekDue,
            monthDone = monthDone,
            monthDue = monthDue,
            allDone = allDone,
            allDue = allDue,
            monthTrend = monthTrend,
            weekdayTrend = weekdayOrdered,
            infoLines = info,
            theme = theme
        )
    }

    private fun trimNumber(v: Double): String =
        if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
}
