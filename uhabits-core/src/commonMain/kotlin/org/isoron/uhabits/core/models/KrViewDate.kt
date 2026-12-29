/*
 * Kalp Ritmi — ana listede görüntülenen tarih penceresinin bitiş günü.
 * 0 = bugün; pozitif değer ileri tarihleri gösterir (Obsidian eklentisindeki gibi).
 */
package org.isoron.uhabits.core.models

import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.getToday

object KrViewDate {
    private var offsetDays: Int = 0

    fun endDate(): LocalDate = getToday().plus(offsetDays)

    fun offset(): Int = offsetDays

    fun setEndDate(date: LocalDate) {
        offsetDays = getToday().daysUntil(date)
    }

    fun goToToday() {
        offsetDays = 0
    }

    fun isToday(): Boolean = offsetDays == 0

    fun shift(days: Int) {
        offsetDays += days
    }
}
