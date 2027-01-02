package com.damir.budget.domain

import com.damir.budget.data.DEFAULT_DAILY_EXPENSE_KINDS
import com.damir.budget.data.DEFAULT_DAILY_INCOME_KINDS
import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class OperationDayTotalsTest {
    private val day = LocalDate.of(2026, 12, 15)

    private fun op(
        kind: OpKind,
        amount: Long,
        expense: Long = 0L,
        income: Long = 0L,
        freeDelta: Long = 0L
    ) = OperationEntity(
        date = day, kind = kind, title = kind.name, amount = amount,
        freeDelta = freeDelta, expenseAmount = expense, incomeAmount = income
    )

    private val operations = listOf(
        op(OpKind.EXPENSE, 150_000L, expense = 150_000L, freeDelta = -150_000L),
        op(OpKind.FUND_PAYOUT, 70_000L, expense = 70_000L),
        op(OpKind.SAVINGS_PAYOUT, 50_000L, expense = 50_000L),
        op(OpKind.CREDIT_PAYMENT, 100_000L, expense = 100_000L),
        op(OpKind.PERSON_DEBT_PAYMENT, 30_000L, expense = 30_000L),
        op(OpKind.LOAN_ISSUED, 200_000L, freeDelta = -200_000L),
        op(OpKind.INCOME, 1_000_000L, income = 1_000_000L, freeDelta = 1_000_000L),
        op(OpKind.PERSON_DEBT_COLLECTION, 105_000L, income = 5_000L, freeDelta = 105_000L),
        op(OpKind.LOAN_RECEIVED, 300_000L, freeDelta = 300_000L),
        // Transfers and adjustments are never part of the daily sums.
        op(OpKind.RESERVE_IN, 40_000L, freeDelta = -40_000L),
        op(OpKind.SAVINGS_IN, 60_000L, freeDelta = -60_000L),
        op(OpKind.ADJUSTMENT, 10_000L, freeDelta = 10_000L)
    )

    @Test
    fun `defaults count report expenses and income, not transfers or loans`() {
        val totals = OperationDayTotals.totals(operations, DEFAULT_DAILY_EXPENSE_KINDS, DEFAULT_DAILY_INCOME_KINDS)
        assertEquals(400_000L, totals.expense)
        assertEquals(1_005_000L, totals.income)
    }

    @Test
    fun `user can disable operation types in the daily sums filter`() {
        val expenses = DEFAULT_DAILY_EXPENSE_KINDS - OpKind.FUND_PAYOUT - OpKind.CREDIT_PAYMENT - OpKind.SAVINGS_PAYOUT
        val income = DEFAULT_DAILY_INCOME_KINDS - OpKind.PERSON_DEBT_COLLECTION
        val totals = OperationDayTotals.totals(operations, expenses, income)
        assertEquals(180_000L, totals.expense)
        assertEquals(1_000_000L, totals.income)
    }

    @Test
    fun `optional loan operations use their face amount when explicitly enabled`() {
        val expenses = DEFAULT_DAILY_EXPENSE_KINDS + OpKind.LOAN_ISSUED
        val income = DEFAULT_DAILY_INCOME_KINDS + OpKind.LOAN_RECEIVED
        val totals = OperationDayTotals.totals(operations, expenses, income)
        assertEquals(600_000L, totals.expense)
        assertEquals(1_305_000L, totals.income)
    }

    @Test
    fun `empty selection yields zero totals`() {
        val totals = OperationDayTotals.totals(operations, emptySet(), emptySet())
        assertEquals(0L, totals.expense)
        assertEquals(0L, totals.income)
    }
}
