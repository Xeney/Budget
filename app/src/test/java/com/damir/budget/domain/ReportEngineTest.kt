package com.damir.budget.domain

import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.CategoryType
import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReportEngineTest {
    private val categories = listOf(
        CategoryEntity(1, "Продукты", CategoryType.EXPENSE, true),
        CategoryEntity(11, "Зарплата", CategoryType.INCOME, true),
        CategoryEntity(12, "Проценты по долгам", CategoryType.INCOME, true)
    )

    private fun op(
        date: LocalDate,
        kind: OpKind,
        amount: Long,
        income: Long = 0,
        expense: Long = 0,
        freeDelta: Long = 0,
        reserveDelta: Long = 0,
        categoryId: Long? = null
    ) = OperationEntity(
        date = date, kind = kind, title = "op", amount = amount,
        freeDelta = freeDelta, reserveDelta = reserveDelta,
        incomeAmount = income, expenseAmount = expense, categoryId = categoryId
    )

    @Test
    fun `loans and reserves are not counted as income or expense`() {
        val day = LocalDate.of(2026, 12, 15)
        val ops = listOf(
            op(day, OpKind.INCOME, 10_000_000L, income = 10_000_000L, freeDelta = 10_000_000L, categoryId = 11),
            op(day, OpKind.RESERVE_IN, 2_000_000L, freeDelta = -2_000_000L, reserveDelta = 2_000_000L),
            op(day, OpKind.LOAN_ISSUED, 1_000_000L, freeDelta = -1_000_000L),
            op(day, OpKind.LOAN_RECEIVED, 500_000L, freeDelta = 500_000L),
            op(day, OpKind.RESERVE_OUT, 1_000_000L, freeDelta = 1_000_000L, reserveDelta = -1_000_000L),
            op(
                day, OpKind.FUND_PAYOUT, 1_000_000L, expense = 1_000_000L,
                freeDelta = -400_000L, reserveDelta = -600_000L, categoryId = 1
            ),
            op(day, OpKind.PERSON_DEBT_COLLECTION, 1_050_000L, income = 50_000L, freeDelta = 1_050_000L, categoryId = 12)
        )
        val report = ReportEngine.buildReport(ops, categories, day.withDayOfMonth(1), day.withDayOfMonth(31))
        assertEquals(10_050_000L, report.totals.income)
        assertEquals(1_000_000L, report.totals.expense)
        assertEquals(9_050_000L, report.totals.balance)
        assertEquals(2_000_000L, report.totals.reserveIn)
        assertEquals(1_600_000L, report.totals.reserveOut)
        assertEquals(400_000L, report.totals.reserveNet)
        assertEquals(10_000_000L, report.incomeByCategory.first { it.name == "Зарплата" }.amount)
        assertEquals(50_000L, report.incomeByCategory.first { it.name == "Проценты по долгам" }.amount)
        assertEquals("Продукты", report.expenseByCategory.single().name)
        assertEquals(1f, report.expenseByCategory.single().share, 0.0001f)
    }

    @Test
    fun `single month uses day bars and multi month uses month bars`() {
        val ops = listOf(
            op(LocalDate.of(2026, 11, 5), OpKind.INCOME, 100_000_00L, income = 100_000_00L, freeDelta = 100_000_00L, categoryId = 11),
            op(LocalDate.of(2026, 12, 10), OpKind.EXPENSE, 20_000_00L, expense = 20_000_00L, freeDelta = -20_000_00L, categoryId = 1)
        )
        val december = ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        assertEquals(BarGrouping.DAY, december.barGrouping)
        assertEquals(31, december.bars.size)
        assertEquals(20_000_00L, december.bars[9].expense)
        assertEquals(0L, december.totals.income)

        val twoMonths = ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31))
        assertEquals(BarGrouping.MONTH, twoMonths.barGrouping)
        assertEquals(2, twoMonths.bars.size)
        assertEquals(100_000_00L, twoMonths.bars[0].income)
        assertEquals(20_000_00L, twoMonths.bars[1].expense)

        val fourMonths = ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 12, 31))
        assertEquals(listOf("сен", "окт", "ноя", "дек"), fourMonths.bars.map { it.label })
    }

    @Test
    fun `long custom ranges are grouped by year`() {
        val ops = listOf(
            op(LocalDate.of(2024, 6, 1), OpKind.INCOME, 10_000_00L, income = 10_000_00L, freeDelta = 10_000_00L),
            op(LocalDate.of(2026, 6, 1), OpKind.EXPENSE, 4_000_00L, expense = 4_000_00L, freeDelta = -4_000_00L)
        )
        val report = ReportEngine.buildReport(ops, categories, LocalDate.of(2024, 1, 1), LocalDate.of(2027, 12, 31))
        assertEquals(BarGrouping.YEAR, report.barGrouping)
        assertEquals(listOf("2024", "2025", "2026", "2027"), report.bars.map { it.label })
        assertEquals(10_000_00L, report.bars[0].income)
        assertEquals(4_000_00L, report.bars[2].expense)
    }

    @Test
    fun `bars carry exact date ranges for drilldown`() {
        val ops = listOf(
            op(LocalDate.of(2026, 3, 10), OpKind.EXPENSE, 500_00L, expense = 500_00L, freeDelta = -500_00L),
            op(LocalDate.of(2026, 4, 2), OpKind.INCOME, 1_000_00L, income = 1_000_00L, freeDelta = 1_000_00L)
        )
        val oneMonth = ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
        assertEquals(LocalDate.of(2026, 3, 10), oneMonth.bars[9].from)
        assertEquals(LocalDate.of(2026, 3, 10), oneMonth.bars[9].to)

        // Partial months: each bar's range is clamped to the selected period.
        val partial = ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 3, 5), LocalDate.of(2026, 4, 10))
        assertEquals(BarGrouping.MONTH, partial.barGrouping)
        assertEquals(LocalDate.of(2026, 3, 5), partial.bars[0].from)
        assertEquals(LocalDate.of(2026, 3, 31), partial.bars[0].to)
        assertEquals(LocalDate.of(2026, 4, 1), partial.bars[1].from)
        assertEquals(LocalDate.of(2026, 4, 10), partial.bars[1].to)

        val years = ReportEngine.buildReport(ops, categories, LocalDate.of(2024, 6, 1), LocalDate.of(2028, 2, 1))
        assertEquals(BarGrouping.YEAR, years.barGrouping)
        assertEquals(LocalDate.of(2024, 6, 1), years.bars[0].from)
        assertEquals(LocalDate.of(2024, 12, 31), years.bars[0].to)
        assertEquals(LocalDate.of(2028, 1, 1), years.bars[4].from)
        assertEquals(LocalDate.of(2028, 2, 1), years.bars[4].to)
    }

    @Test
    fun `reversed custom dates are normalised`() {
        val ops = listOf(op(LocalDate.of(2026, 12, 10), OpKind.EXPENSE, 500_00L, expense = 500_00L, freeDelta = -500_00L))
        val report = ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 12, 1), report.from)
        assertEquals(LocalDate.of(2026, 12, 31), report.to)
        assertEquals(500_00L, report.totals.expense)
    }
}
