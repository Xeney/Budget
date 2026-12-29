package com.damir.budget.domain

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Serializable
enum class Recurrence(val label: String) {
    NONE("Один раз"),
    MONTHLY("Каждый месяц"),
    YEARLY("Каждый год")
}

data class PayoutSpec(
    val id: Long,
    val fundId: Long,
    val title: String,
    val amount: Long,
    val firstDueDate: LocalDate,
    val recurrence: Recurrence,
    val categoryId: Long? = null
)

data class PayoutOccurrence(
    val rule: PayoutSpec,
    val dueDate: LocalDate
)

data class FundPlan(
    val nearest: PayoutOccurrence?,
    val amount: Long,
    val balance: Long,
    val shortfall: Long,
    val monthsLeft: Int,
    val monthlyNeed: Long,
    val progress: Float,
    val isOverdue: Boolean
)

object FundEngine {
    private const val MAX_OCCURRENCES = 5000

    /** Earliest unpaid occurrence of the rule, or null if a one-time payout is already paid. */
    fun nextOccurrence(rule: PayoutSpec, paidDueDates: Set<LocalDate>): PayoutOccurrence? {
        for (k in 0 until MAX_OCCURRENCES) {
            val date: LocalDate = when (rule.recurrence) {
                Recurrence.NONE -> rule.firstDueDate
                Recurrence.MONTHLY -> rule.firstDueDate.plusMonths(k.toLong())
                Recurrence.YEARLY -> rule.firstDueDate.plusYears(k.toLong())
            }
            if (date !in paidDueDates) return PayoutOccurrence(rule, date)
            if (rule.recurrence == Recurrence.NONE) return null
        }
        return null
    }

    /** Next unpaid occurrence for every rule, sorted by date. */
    fun upcoming(
        rules: List<PayoutSpec>,
        paidByRule: Map<Long, Set<LocalDate>>
    ): List<PayoutOccurrence> =
        rules.mapNotNull { rule ->
            nextOccurrence(rule, paidByRule[rule.id].orEmpty())
        }.sortedBy { it.dueDate }

    fun plan(
        balance: Long,
        occurrences: List<PayoutOccurrence>,
        today: LocalDate
    ): FundPlan {
        val nearest = occurrences.minByOrNull { it.dueDate }
        if (nearest == null) {
            return FundPlan(null, 0L, balance, 0L, 0, 0L, 0f, false)
        }
        val amount = nearest.rule.amount
        val shortfall = (amount - balance).coerceAtLeast(0L)
        val monthsLeft = Dates.monthsUntil(today, nearest.dueDate)
        val monthlyNeed = if (shortfall == 0L) 0L else ceilDiv(shortfall, monthsLeft.toLong())
        val progress = if (amount <= 0L) 0f else (balance.toDouble() / amount.toDouble()).coerceIn(0.0, 1.0).toFloat()
        val overdue = nearest.dueDate.isBefore(today) && shortfall > 0L
        return FundPlan(
            nearest = nearest,
            amount = amount,
            balance = balance,
            shortfall = shortfall,
            monthsLeft = monthsLeft,
            monthlyNeed = monthlyNeed,
            progress = progress,
            isOverdue = overdue
        )
    }

    fun ceilDiv(value: Long, divisor: Long): Long {
        if (value <= 0L) return 0L
        return value / divisor + if (value % divisor != 0L) 1L else 0L
    }

    /** Number of days until due (negative when overdue). */
    fun daysUntil(today: LocalDate, due: LocalDate): Long =
        ChronoUnit.DAYS.between(today, due)
}
