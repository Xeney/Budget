package com.damir.budget.domain

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Serializable
enum class DebtDirection(val label: String) {
    OWED_BY_ME("Я должен"),
    OWED_TO_ME("Мне должны")
}

@Serializable
enum class PersonDebtMode(val label: String, val shortDescription: String) {
    ANNUITY("Равными платежами", "Платёж каждый месяц: проценты и часть долга"),
    INTEREST_ONLY("Проценты каждый месяц", "Каждый месяц только проценты, весь долг — в конце"),
    AT_END("Одним платежом в конце", "Ничего не платите до конца срока, проценты простые")
}

data class PersonDebtState(
    val principal: Long,
    val annualRateBp: Long,
    val mode: PersonDebtMode,
    val nextPaymentDate: LocalDate,
    val endDate: LocalDate,
    val startDate: LocalDate,
    val paymentDay: Int
)

data class PersonDebtScheduleRow(
    val periodNumber: Int,
    val dueDate: LocalDate,
    val payment: Long,
    val interest: Long,
    val principal: Long,
    val balanceAfter: Long,
    val isFinal: Boolean
)

data class PersonDebtProjection(
    val rows: List<PersonDebtScheduleRow>,
    val nextDueDate: LocalDate?,
    val scheduledPayment: Long,
    val periodsRemaining: Int,
    val totalPayments: Long,
    val totalInterest: Long,
    val payoffDate: LocalDate?,
    val isOverdue: Boolean
)

data class PersonDebtPaymentDefaults(
    val dueDate: LocalDate,
    val interestNow: Long,
    val scheduledPayment: Long,
    val maxPayment: Long,
    val periodsRemaining: Int,
    val isFinalPeriod: Boolean,
    val isOverdue: Boolean
)

data class PersonDebtPaymentOutcome(
    val dueDate: LocalDate,
    val paidDate: LocalDate,
    val amount: Long,
    val interestPart: Long,
    val principalPart: Long,
    val principalBefore: Long,
    val principalAfter: Long,
    val nextDateBefore: LocalDate,
    val nextDateAfter: LocalDate,
    val periodsRemainingBefore: Int,
    val closed: Boolean,
    val wasOverdue: Boolean,
    val newState: PersonDebtState,
    /** Interest that was accrued for this period (may be larger than interestPart if underpaid). */
    val accruedInterest: Long
)

object PersonDebtEngine {
    const val MAX_PERIODS = 1200

    fun isMonthly(mode: PersonDebtMode): Boolean = mode != PersonDebtMode.AT_END

    /** Number of remaining monthly periods, at least 1 (overdue state also counts as 1). */
    fun periodsRemaining(nextPaymentDate: LocalDate, endDate: LocalDate): Int {
        val diff = ChronoUnit.MONTHS.between(
            YearMonth.from(nextPaymentDate),
            YearMonth.from(endDate)
        ).toInt()
        return if (diff >= 0) diff + 1 else 1
    }

    fun validate(state: PersonDebtState) {
        require(state.principal > 0L) { "Сумма долга должна быть больше нуля" }
        require(state.annualRateBp >= 0L) { "Ставка не может быть отрицательной" }
        if (isMonthly(state.mode)) {
            require(!state.endDate.isBefore(state.nextPaymentDate)) {
                "Дата возврата не может быть раньше ближайшего платежа"
            }
            require(periodsRemaining(state.nextPaymentDate, state.endDate) <= MAX_PERIODS) {
                "Слишком большой срок"
            }
        } else {
            require(!state.endDate.isBefore(state.startDate)) {
                "Дата возврата не может быть раньше даты выдачи"
            }
        }
    }

    /** The due date of the next scheduled payment. */
    fun nextDueDate(state: PersonDebtState): LocalDate {
        if (state.mode == PersonDebtMode.AT_END) return state.endDate
        val next = state.nextPaymentDate
        val end = state.endDate
        if (next > end) return next
        val n = periodsRemaining(next, end)
        return if (n == 1) end else next
    }

    /** Simple-interest payoff for "one payment at the end" as of [date]. */
    fun payoffAt(state: PersonDebtState, date: LocalDate): Long {
        val days = ChronoUnit.DAYS.between(state.startDate, date).coerceAtLeast(0L)
        val interest = Money.simpleInterest(state.principal, state.annualRateBp, days)
        return state.principal + interest
    }

    fun paymentDefaults(state: PersonDebtState, today: LocalDate = LocalDate.now()): PersonDebtPaymentDefaults {
        require(state.principal > 0L) { "Долг уже закрыт" }
        if (state.mode == PersonDebtMode.AT_END) {
            val payoff = payoffAt(state, today)
            val interestNow = payoff - state.principal
            return PersonDebtPaymentDefaults(
                dueDate = state.endDate,
                interestNow = interestNow,
                scheduledPayment = payoff,
                maxPayment = payoff,
                periodsRemaining = 1,
                isFinalPeriod = true,
                isOverdue = state.endDate.isBefore(today)
            )
        }
        val next = state.nextPaymentDate
        val end = state.endDate
        val overdueAnchor = next > end
        val n = periodsRemaining(next, end)
        val due = nextDueDate(state)
        val interest = Money.monthlyInterest(state.principal, state.annualRateBp)
        val payoff = state.principal + interest
        val scheduled: Long = when {
            overdueAnchor || n == 1 -> payoff
            state.mode == PersonDebtMode.ANNUITY ->
                Money.annuityPayment(state.principal, state.annualRateBp, n)
                    .coerceAtMost(payoff)
                    .coerceAtLeast(interest)
            else -> interest
        }
        return PersonDebtPaymentDefaults(
            dueDate = due,
            interestNow = interest,
            scheduledPayment = scheduled,
            maxPayment = payoff,
            periodsRemaining = if (overdueAnchor) 1 else n,
            isFinalPeriod = overdueAnchor || n == 1,
            isOverdue = due.isBefore(today) || overdueAnchor
        )
    }

    fun projection(state: PersonDebtState, today: LocalDate = LocalDate.now()): PersonDebtProjection {
        if (state.principal <= 0L) {
            return PersonDebtProjection(
                rows = emptyList(), nextDueDate = null, scheduledPayment = 0L,
                periodsRemaining = 0, totalPayments = 0L, totalInterest = 0L,
                payoffDate = null, isOverdue = false
            )
        }
        if (state.mode == PersonDebtMode.AT_END) {
            val days = ChronoUnit.DAYS.between(state.startDate, state.endDate).coerceAtLeast(0L)
            val interest = Money.simpleInterest(state.principal, state.annualRateBp, days)
            val total = state.principal + interest
            val row = PersonDebtScheduleRow(
                periodNumber = 1,
                dueDate = state.endDate,
                payment = total,
                interest = interest,
                principal = state.principal,
                balanceAfter = 0L,
                isFinal = true
            )
            return PersonDebtProjection(
                rows = listOf(row),
                nextDueDate = state.endDate,
                scheduledPayment = total,
                periodsRemaining = 1,
                totalPayments = total,
                totalInterest = interest,
                payoffDate = state.endDate,
                isOverdue = state.endDate.isBefore(today)
            )
        }

        val dates = monthlyDates(state)
        if (dates.isEmpty()) {
            return PersonDebtProjection(
                rows = emptyList(), nextDueDate = null, scheduledPayment = 0L,
                periodsRemaining = 0, totalPayments = 0L, totalInterest = 0L,
                payoffDate = null, isOverdue = false
            )
        }
        var balance = state.principal
        var totalPayments = 0L
        var totalInterest = 0L
        val rows = ArrayList<PersonDebtScheduleRow>(dates.size)
        val n = dates.size
        dates.forEachIndexed { idx, date ->
            val periodsLeft = n - idx
            val interest = Money.monthlyInterest(balance, state.annualRateBp)
            val payoff = balance + interest
            val isFinal = periodsLeft == 1
            val payment: Long
            val principalPart: Long
            if (isFinal) {
                payment = payoff
                principalPart = balance
            } else if (state.mode == PersonDebtMode.ANNUITY) {
                val annuity = Money.annuityPayment(balance, state.annualRateBp, periodsLeft)
                payment = annuity.coerceAtMost(payoff).coerceAtLeast(interest)
                principalPart = (payment - interest).coerceIn(0L, balance)
            } else {
                payment = interest
                principalPart = 0L
            }
            balance -= principalPart
            totalPayments += payment
            totalInterest += interest
            rows += PersonDebtScheduleRow(
                periodNumber = idx + 1,
                dueDate = date,
                payment = payment,
                interest = interest,
                principal = principalPart,
                balanceAfter = balance,
                isFinal = isFinal
            )
        }
        val first = rows.first()
        return PersonDebtProjection(
            rows = rows,
            nextDueDate = first.dueDate,
            scheduledPayment = first.payment,
            periodsRemaining = rows.size,
            totalPayments = totalPayments,
            totalInterest = totalInterest,
            payoffDate = rows.last().dueDate,
            isOverdue = first.dueDate.isBefore(today)
        )
    }

    /**
     * Applies an actual payment (no database side effects).
     * For monthly modes any positive amount up to the current payoff is accepted.
     * Unpaid interest is added to the debt; future payments are recalculated so the
     * agreed end date stays the same (unless the final period was underpaid -> overdue).
     */
    fun applyPayment(
        state: PersonDebtState,
        amountInput: Long,
        paidDate: LocalDate
    ): PersonDebtPaymentOutcome {
        val defaults = paymentDefaults(state, paidDate)
        require(amountInput > 0L) { "Платёж должен быть больше нуля" }
        val principalBefore = state.principal

        if (state.mode == PersonDebtMode.AT_END) {
            val accrued = payoffAt(state, paidDate) - principalBefore
            val amount = amountInput
            val principalPart = minOf(amount, principalBefore).coerceAtLeast(0L)
            val interestPart = (amount - principalPart).coerceAtLeast(0L)
            val newState = state.copy(principal = 0L, nextPaymentDate = state.endDate)
            return PersonDebtPaymentOutcome(
                dueDate = state.endDate,
                paidDate = paidDate,
                amount = amount,
                interestPart = interestPart,
                principalPart = principalPart,
                principalBefore = principalBefore,
                principalAfter = 0L,
                nextDateBefore = state.nextPaymentDate,
                nextDateAfter = state.nextPaymentDate,
                periodsRemainingBefore = 1,
                closed = true,
                wasOverdue = state.endDate.isBefore(paidDate),
                newState = newState,
                accruedInterest = accrued
            )
        }

        val amount = amountInput.coerceAtMost(defaults.maxPayment)
        val interest = defaults.interestNow
        val interestPart = minOf(amount, interest)
        val principalPart = (amount - interestPart).coerceAtLeast(0L)
        val after = principalBefore + interest - amount
        val closed = after <= 0L
        val nextDateAfter: LocalDate
        val newPrincipal: Long
        if (closed) {
            newPrincipal = 0L
            nextDateAfter = defaults.dueDate
        } else {
            newPrincipal = after
            val nBefore = defaults.periodsRemaining
            nextDateAfter = if (nBefore > 1) {
                val candidate = Dates.nextMonthly(state.nextPaymentDate, state.paymentDay)
                if (candidate > state.endDate) state.endDate else candidate
            } else {
                Dates.nextMonthly(defaults.dueDate, state.paymentDay)
            }
        }
        val newState = state.copy(
            principal = newPrincipal,
            nextPaymentDate = nextDateAfter
        )
        return PersonDebtPaymentOutcome(
            dueDate = defaults.dueDate,
            paidDate = paidDate,
            amount = amount,
            interestPart = interestPart,
            principalPart = principalPart,
            principalBefore = principalBefore,
            principalAfter = newPrincipal,
            nextDateBefore = state.nextPaymentDate,
            nextDateAfter = nextDateAfter,
            periodsRemainingBefore = defaults.periodsRemaining,
            closed = closed,
            wasOverdue = defaults.isOverdue,
            newState = newState,
            accruedInterest = interest
        )
    }

    /** All scheduled dates starting from the next due date through [endDate]. */
    private fun monthlyDates(state: PersonDebtState): List<LocalDate> {
        val next = state.nextPaymentDate
        val end = state.endDate
        if (next > end) return listOf(next) // overdue continuation
        val n = periodsRemaining(next, end)
        if (n == 1) return listOf(end)
        val dates = ArrayList<LocalDate>(n)
        for (i in 0 until n - 1) {
            val ym = YearMonth.from(next).plusMonths(i.toLong())
            dates += if (i == 0) next else Dates.dateInMonth(ym, state.paymentDay)
        }
        dates += end
        return dates
    }
}
