package org.isoron.uhabits.core.models

import org.isoron.platform.time.getToday
import org.isoron.uhabits.core.BaseUnitTest
import kotlin.test.Test

class FutureEntryTest : BaseUnitTest() {
    @Test
    fun testFutureBoolean() {
        val h = modelFactory.buildHabit()
        h.name = "x"
        h.type = HabitType.YES_NO
        h.originalEntries.add(Entry(getToday(), Entry.YES_MANUAL))
        h.recompute()
        h.originalEntries.add(Entry(getToday().plus(5), Entry.YES_MANUAL))
        h.recompute()
        h.computedEntries.get(getToday().plus(5))
    }

    @Test
    fun testFutureNumerical() {
        val h = modelFactory.buildHabit()
        h.name = "y"
        h.type = HabitType.NUMERICAL
        h.targetValue = 5.0
        h.originalEntries.add(Entry(getToday(), 3000))
        h.recompute()
        h.originalEntries.add(Entry(getToday().plus(5), 7000))
        h.recompute()
        h.computedEntries.get(getToday().plus(5))
    }
}
