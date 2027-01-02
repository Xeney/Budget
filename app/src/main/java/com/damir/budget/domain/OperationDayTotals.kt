package com.damir.budget.domain

import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity

data class DailyTotals(val expense: Long, val income: Long)

/**
 * Configurable totals shown in the day headers of the "Операции" screen.
 *
 * Only operation types selected in the in-screen filter are counted. Loan operations use their
 * face amount when the user explicitly enables them, because in the main reports they are
 * transfers rather than expenses/income. Transfers to funds, reserves and jars are never counted
 * here.
 */
object OperationDayTotals {
    fun totals(
        operations: List<OperationEntity>,
        expenseKinds: Set<OpKind>,
        incomeKinds: Set<OpKind>
    ): DailyTotals {
        var expense = 0L
        var income = 0L
        operations.forEach { op ->
            if (op.kind in expenseKinds) {
                val amount = if (op.kind == OpKind.LOAN_ISSUED) op.amount else op.expenseAmount
                if (amount > 0L) expense += amount
            }
            if (op.kind in incomeKinds) {
                val amount = if (op.kind == OpKind.LOAN_RECEIVED) op.amount else op.incomeAmount
                if (amount > 0L) income += amount
            }
        }
        return DailyTotals(expense = expense, income = income)
    }
}
