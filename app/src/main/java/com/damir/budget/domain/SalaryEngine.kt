package com.damir.budget.domain

import java.time.LocalDate
import java.time.YearMonth

data class SalarySchedule(
    val expectedAmount: Long,
    val dayOfMonth: Int,
    val enabled: Boolean
)

object SalaryEngine {
    fun monthKey(ym: YearMonth): String = "%04d-%02d".format(ym.year, ym.monthValue)

    fun monthKey(date: LocalDate): String = monthKey(YearMonth.from(date))

    fun yearMonthFromKey(key: String): YearMonth? {
        val parts = key.split('-')
        if (parts.size != 2) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (m !in 1..12) return null
        return YearMonth.of(y, m)
    }

    fun dueDateFor(yearMonth: YearMonth, dayOfMonth: Int): LocalDate =
        Dates.dateInMonth(yearMonth, dayOfMonth.coerceIn(1, 31))

    /**
     * True when the salary day has arrived in the current month, but the user
     * has neither confirmed the income nor skipped this month yet.
     */
    fun isPending(
        schedule: SalarySchedule,
        today: LocalDate,
        confirmedMonthKeys: Set<String>,
        skippedMonthKeys: Set<String>
    ): Boolean {
        if (!schedule.enabled || schedule.expectedAmount <= 0L) return false
        val ym = YearMonth.from(today)
        if (today.isBefore(dueDateFor(ym, schedule.dayOfMonth))) return false
        val key = monthKey(ym)
        return key !in confirmedMonthKeys && key !in skippedMonthKeys
    }

    /** Next date on which the salary question will appear (today if it is already pending). */
    fun nextAskDate(schedule: SalarySchedule, today: LocalDate): LocalDate {
        val currentDue = dueDateFor(YearMonth.from(today), schedule.dayOfMonth)
        return if (today.isBefore(currentDue)) currentDue
        else dueDateFor(YearMonth.from(today).plusMonths(1), schedule.dayOfMonth)
    }
}
