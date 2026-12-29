package com.damir.budget.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.min

object Dates {
    private val MONTHS_SHORT = arrayOf(
        "янв", "фев", "мар", "апр", "май", "июн",
        "июл", "авг", "сен", "окт", "ноя", "дек"
    )
    private val MONTHS_FULL = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )
    private val MONTHS_GENITIVE = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )

    fun format(date: LocalDate): String =
        "${date.dayOfMonth} ${MONTHS_SHORT[date.monthValue - 1]} ${date.year}"

    fun formatShort(date: LocalDate): String =
        "${date.dayOfMonth} ${MONTHS_SHORT[date.monthValue - 1]}"

    fun formatDayMonthGenitive(date: LocalDate): String =
        "${date.dayOfMonth} ${MONTHS_GENITIVE[date.monthValue - 1]}"

    fun formatHeader(date: LocalDate): String {
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("ru"))
        return "${formatDayMonthGenitive(date)} ${date.year}, $weekday"
    }

    fun monthTitle(ym: YearMonth): String =
        "${MONTHS_FULL[ym.monthValue - 1]} ${ym.year}"

    fun monthTitleGenitive(ym: YearMonth): String =
        "${MONTHS_GENITIVE[ym.monthValue - 1]} ${ym.year}"

    /** Date of the monthly payment in [ym], clamped to the last day of a short month. */
    fun dateInMonth(ym: YearMonth, dayOfMonth: Int): LocalDate =
        ym.atDay(min(dayOfMonth.coerceIn(1, 31), ym.lengthOfMonth()))

    fun addMonthsAnchored(anchor: LocalDate, months: Int): LocalDate =
        anchor.plusMonths(months.toLong())

    /** Next month's occurrence relative to [current], keeping the original payment day. */
    fun nextMonthly(current: LocalDate, paymentDay: Int): LocalDate {
        val ym = YearMonth.from(current).plusMonths(1)
        return dateInMonth(ym, paymentDay)
    }

    fun daysBetweenInclusive(start: LocalDate, end: LocalDate): Long =
        ChronoUnit.DAYS.between(start, end)

    /**
     * How many saving months remain until [due] (used for "откладывать в месяц").
     * Any part of the current month counts as one month; overdue counts as one.
     */
    fun monthsUntil(from: LocalDate, due: LocalDate): Int {
        if (!due.isAfter(from)) return 1
        val full = ChronoUnit.MONTHS.between(from, due).toInt()
        val afterFull = from.plusMonths(full.toLong())
        val extra = if (afterFull.isBefore(due)) 1 else 0
        return (full + extra).coerceAtLeast(1)
    }

    /** Number of calendar months from [from] to [to] inclusive, at least 1. */
    fun monthsInclusive(from: LocalDate, to: LocalDate): Int {
        val diff = ChronoUnit.MONTHS.between(
            YearMonth.from(from),
            YearMonth.from(to)
        ).toInt()
        return (diff + 1).coerceAtLeast(1)
    }

    fun epochDay(date: LocalDate): Long = date.toEpochDay()

    fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}
