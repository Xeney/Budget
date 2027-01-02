package com.damir.budget.domain

import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.OperationEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class BarGrouping { DAY, MONTH, YEAR }

data class ReportTotals(
    val income: Long,
    val expense: Long,
    val reserveIn: Long,
    val reserveOut: Long,
    val freeDelta: Long
) {
    val balance: Long get() = income - expense
    val reserveNet: Long get() = reserveIn - reserveOut
}

data class CategorySlice(
    val categoryId: Long?,
    val name: String,
    val amount: Long,
    val share: Float
)

data class ReportBar(
    val label: String,
    val income: Long,
    val expense: Long,
    /** Inclusive period covered by this bar (used for tapping a bar to open its operations). */
    val from: LocalDate,
    val to: LocalDate
)

data class PeriodReport(
    val from: LocalDate,
    val to: LocalDate,
    val totals: ReportTotals,
    val expenseByCategory: List<CategorySlice>,
    val incomeByCategory: List<CategorySlice>,
    val bars: List<ReportBar>,
    val barGrouping: BarGrouping
)

object ReportEngine {
    private val MONTHS_SHORT = arrayOf(
        "янв", "фев", "мар", "апр", "май", "июн",
        "июл", "авг", "сен", "окт", "ноя", "дек"
    )

    fun buildReport(
        operations: List<OperationEntity>,
        categories: List<CategoryEntity>,
        from: LocalDate,
        to: LocalDate
    ): PeriodReport {
        val start = if (from.isAfter(to)) to else from
        val end = if (from.isAfter(to)) from else to
        val inRange = operations.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
        val categoryNames = categories.associate { it.id to it.name }

        var income = 0L
        var expense = 0L
        var reserveIn = 0L
        var reserveOut = 0L
        var freeDelta = 0L
        inRange.forEach {
            income += it.incomeAmount
            expense += it.expenseAmount
            if (it.reserveDelta > 0) reserveIn += it.reserveDelta else reserveOut += -it.reserveDelta
            freeDelta += it.freeDelta
        }
        val totals = ReportTotals(income, expense, reserveIn, reserveOut, freeDelta)

        fun slices(selector: (OperationEntity) -> Long, total: Long): List<CategorySlice> {
            val map = HashMap<Long?, Long>()
            inRange.forEach { op ->
                val amount = selector(op)
                if (amount > 0) map[op.categoryId] = (map[op.categoryId] ?: 0L) + amount
            }
            return map.map { (id, amount) ->
                CategorySlice(
                    categoryId = id,
                    name = id?.let { categoryNames[it] } ?: "Без категории",
                    amount = amount,
                    share = if (total > 0) amount.toFloat() / total.toFloat() else 0f
                )
            }.sortedByDescending { it.amount }
        }

        val startMonth = YearMonth.from(start)
        val endMonth = YearMonth.from(end)
        val months = ChronoUnit.MONTHS.between(startMonth, endMonth).toInt() + 1
        val grouping: BarGrouping
        val bars: MutableList<ReportBar>
        when {
            startMonth == endMonth -> {
                grouping = BarGrouping.DAY
                val days = ChronoUnit.DAYS.between(start, end).toInt() + 1
                val inc = LongArray(days)
                val exp = LongArray(days)
                inRange.forEach { op ->
                    val idx = ChronoUnit.DAYS.between(start, op.date).toInt()
                    if (idx in 0 until days) {
                        inc[idx] += op.incomeAmount
                        exp[idx] += op.expenseAmount
                    }
                }
                bars = MutableList(days) { i ->
                    val date = start.plusDays(i.toLong())
                    ReportBar(label = (i + 1).toString(), income = inc[i], expense = exp[i], from = date, to = date)
                }
            }
            months <= 36 -> {
                grouping = BarGrouping.MONTH
                val inc = LongArray(months)
                val exp = LongArray(months)
                inRange.forEach { op ->
                    val idx = ChronoUnit.MONTHS.between(startMonth, YearMonth.from(op.date)).toInt()
                    if (idx in 0 until months) {
                        inc[idx] += op.incomeAmount
                        exp[idx] += op.expenseAmount
                    }
                }
                bars = MutableList(months) { i ->
                    val ym = startMonth.plusMonths(i.toLong())
                    val label = if (months > 12) {
                        "${MONTHS_SHORT[ym.monthValue - 1]} ${(ym.year % 100).toString().padStart(2, '0')}"
                    } else {
                        MONTHS_SHORT[ym.monthValue - 1]
                    }
                    ReportBar(
                        label = label, income = inc[i], expense = exp[i],
                        from = maxOf(start, ym.atDay(1)),
                        to = minOf(end, ym.atEndOfMonth())
                    )
                }
            }
            else -> {
                grouping = BarGrouping.YEAR
                val startYear = start.year
                val endYear = end.year
                val years = endYear - startYear + 1
                val inc = LongArray(years)
                val exp = LongArray(years)
                inRange.forEach { op ->
                    val idx = op.date.year - startYear
                    if (idx in 0 until years) {
                        inc[idx] += op.incomeAmount
                        exp[idx] += op.expenseAmount
                    }
                }
                bars = MutableList(years) { i ->
                    val year = startYear + i
                    ReportBar(
                        label = year.toString(), income = inc[i], expense = exp[i],
                        from = maxOf(start, LocalDate.of(year, 1, 1)),
                        to = minOf(end, LocalDate.of(year, 12, 31))
                    )
                }
            }
        }

        return PeriodReport(
            from = start,
            to = end,
            totals = totals,
            expenseByCategory = slices({ it.expenseAmount }, expense),
            incomeByCategory = slices({ it.incomeAmount }, income),
            bars = bars,
            barGrouping = grouping
        )
    }
}
