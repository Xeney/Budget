package com.damir.budget.domain

import java.math.RoundingMode
import java.time.LocalDate

/**
 * Credit state needed by the calculation engine.
 *
 * [anchorDate] is the date of the payment with number 0 in the current anchor.
 * The next payment is due on anchorDate.plusMonths(paidPeriods).
 * [targetPeriods] is how many payments (including the next one) remain until the planned payoff date.
 */
data class CreditPlanState(
    val balance: Long,
    val annualRateBp: Long,
    val mandatoryPayment: Long,
    val plannedExtra: Long,
    val anchorDate: LocalDate,
    val paidPeriods: Int,
    val targetPeriods: Int
) {
    val nextDueDate: LocalDate
        get() = anchorDate.plusMonths(paidPeriods.toLong())

    val plannedPayoffDate: LocalDate?
        get() = if (balance <= 0L || targetPeriods <= 0) null
        else anchorDate.plusMonths((paidPeriods + targetPeriods - 1).toLong())
}

data class CreditScheduleRow(
    val periodNumber: Int,
    val dueDate: LocalDate,
    val payment: Long,
    val mandatoryPart: Long,
    val earlyPart: Long,
    val interest: Long,
    val principal: Long,
    val balanceAfter: Long,
    val isFinal: Boolean
)

data class CreditProjection(
    val rows: List<CreditScheduleRow>,
    val totalPayments: Long,
    val totalInterest: Long,
    val totalEarly: Long,
    val payoffDate: LocalDate
) {
    val periods: Int get() = rows.size
}

data class CreditPaymentDefaults(
    val dueDate: LocalDate,
    val interest: Long,
    val mandatoryPaid: Long,
    val maxEarly: Long,
    val plannedEarly: Long,
    val plannedTotal: Long
)

data class CreditPaymentOutcome(
    val dueDate: LocalDate,
    val interest: Long,
    val mandatoryPaid: Long,
    val earlyPaid: Long,
    val totalPaid: Long,
    val principalPaid: Long,
    val balanceBefore: Long,
    val balanceAfter: Long,
    val paidPeriodsBefore: Int,
    val closed: Boolean,
    val targetShifted: Boolean,
    val oldTargetDate: LocalDate,
    val newPlannedExtra: Long,
    val newTargetPeriods: Int,
    val newTargetDate: LocalDate?,
    /** State after the payment. */
    val newState: CreditPlanState
)

object CreditEngine {
    const val MAX_PERIODS = 1200

    /**
     * Simulates payments from [CreditPlanState] starting at the next unpaid period.
     * Returns null when the debt never closes (payments do not cover interest / too small).
     */
    fun simulate(state: CreditPlanState, maxPeriods: Int = MAX_PERIODS): CreditProjection? {
        if (state.balance <= 0L) return null
        if (state.mandatoryPayment < 0L || state.plannedExtra < 0L) return null
        val rows = ArrayList<CreditScheduleRow>()
        var balance = state.balance
        var totalPayments = 0L
        var totalInterest = 0L
        var totalEarly = 0L

        for (k in 0 until maxPeriods) {
            if (balance <= 0L) break
            val dueDate = state.anchorDate.plusMonths((state.paidPeriods + k).toLong())
            val interest = Money.monthlyInterest(balance, state.annualRateBp)
            val payoff = balance + interest
            val mandatory = minOf(state.mandatoryPayment, payoff).coerceAtLeast(0L)
            val afterMandatory = payoff - mandatory
            val early = minOf(state.plannedExtra, afterMandatory).coerceAtLeast(0L)
            val payment = mandatory + early
            val principal = payment - interest
            val newBalance = balance - principal

            // Payments do not even cover accrued interest -> the debt can never be closed.
            if (newBalance >= balance) return null

            totalPayments += payment
            totalInterest += interest
            totalEarly += early
            balance = newBalance
            rows += CreditScheduleRow(
                periodNumber = state.paidPeriods + k + 1,
                dueDate = dueDate,
                payment = payment,
                mandatoryPart = mandatory,
                earlyPart = early,
                interest = interest,
                principal = principal,
                balanceAfter = balance.coerceAtLeast(0L),
                isFinal = balance <= 0L
            )
            if (balance <= 0L) break
        }
        if (balance > 0L) return null
        return CreditProjection(
            rows = rows,
            totalPayments = totalPayments,
            totalInterest = totalInterest,
            totalEarly = totalEarly,
            payoffDate = rows.last().dueDate
        )
    }

    /**
     * Level extra payment (on top of the mandatory one) needed to close [balance]
     * in exactly [periods] payments. The result is rounded up to a kopeck so the
     * target date is never missed because of rounding.
     */
    fun requiredExtra(
        balance: Long,
        annualRateBp: Long,
        mandatoryPayment: Long,
        periods: Int
    ): Long {
        if (balance <= 0L || periods <= 0) return 0L
        val totalRequired = Money.annuityPayment(
            principal = balance,
            annualRateBp = annualRateBp,
            months = periods,
            rounding = RoundingMode.CEILING
        )
        return (totalRequired - mandatoryPayment).coerceAtLeast(0L)
    }

    /** Builds a state for a new credit / for changed terms. */
    fun newState(
        balance: Long,
        annualRateBp: Long,
        mandatoryPayment: Long,
        plannedExtra: Long,
        anchorDate: LocalDate
    ): CreditPlanState {
        val base = CreditPlanState(
            balance = balance,
            annualRateBp = annualRateBp,
            mandatoryPayment = mandatoryPayment,
            plannedExtra = plannedExtra.coerceAtLeast(0L),
            anchorDate = anchorDate,
            paidPeriods = 0,
            targetPeriods = 1
        )
        val projection = simulate(base)
            ?: throw IllegalArgumentException(
                "Платёж слишком мал: проценты не покрываются. Увеличьте обязательный или досрочный платёж."
            )
        return base.copy(targetPeriods = projection.periods)
    }

    /** Changes the planned monthly extra payment. The payoff date is recalculated (may become earlier). */
    fun withExtra(state: CreditPlanState, newExtra: Long): CreditPlanState {
        require(newExtra >= 0L) { "Досрочный платёж не может быть отрицательным" }
        val candidate = state.copy(plannedExtra = newExtra)
        val projection = simulate(candidate)
            ?: throw IllegalArgumentException(
                "С таким платежом долг не закрывается: платежи не покрывают проценты."
            )
        return candidate.copy(targetPeriods = projection.periods)
    }

    /** Keeps [newTargetPeriods] as the payoff target and computes the required extra payment. */
    fun withTargetPeriods(state: CreditPlanState, newTargetPeriods: Int): CreditPlanState {
        require(newTargetPeriods >= 1) { "Дата закрытия должна быть позже ближайшего платежа" }
        val extra = requiredExtra(
            balance = state.balance,
            annualRateBp = state.annualRateBp,
            mandatoryPayment = state.mandatoryPayment,
            periods = newTargetPeriods
        )
        val candidate = state.copy(plannedExtra = extra, targetPeriods = newTargetPeriods)
        val projection = simulate(candidate)
            ?: throw IllegalArgumentException("Не удалось построить график с такими условиями")
        return candidate.copy(targetPeriods = projection.periods)
    }

    /** Applies edited terms (balance, rate, mandatory payment, extra, next due date). */
    fun withTerms(
        state: CreditPlanState,
        balance: Long,
        annualRateBp: Long,
        mandatoryPayment: Long,
        plannedExtra: Long,
        nextDueDate: LocalDate
    ): CreditPlanState {
        val anchorChanged = nextDueDate != state.nextDueDate
        val base = state.copy(
            balance = balance,
            annualRateBp = annualRateBp,
            mandatoryPayment = mandatoryPayment,
            plannedExtra = plannedExtra.coerceAtLeast(0L),
            anchorDate = if (anchorChanged) nextDueDate else state.anchorDate,
            paidPeriods = if (anchorChanged) 0 else state.paidPeriods
        )
        val projection = simulate(base)
            ?: throw IllegalArgumentException(
                "С такими условиями долг не закрывается: платежи не покрывают проценты."
            )
        return base.copy(targetPeriods = projection.periods)
    }

    fun paymentDefaults(state: CreditPlanState): CreditPaymentDefaults {
        require(state.balance > 0L) { "Кредит уже закрыт" }
        val dueDate = state.nextDueDate
        val interest = Money.monthlyInterest(state.balance, state.annualRateBp)
        val payoff = state.balance + interest
        val mandatoryPaid = minOf(state.mandatoryPayment, payoff)
        val maxEarly = (payoff - mandatoryPaid).coerceAtLeast(0L)
        val plannedEarly = minOf(state.plannedExtra, maxEarly)
        return CreditPaymentDefaults(
            dueDate = dueDate,
            interest = interest,
            mandatoryPaid = mandatoryPaid,
            maxEarly = maxEarly,
            plannedEarly = plannedEarly,
            plannedTotal = mandatoryPaid + plannedEarly
        )
    }

    /**
     * Pure calculation of a payment. No database changes.
     *
     * Rules:
     *  - mandatory payment is always paid in full (capped by the remaining payoff);
     *  - [earlyInput] is any amount from 0 to maxEarly; 0 means "skip the early payment this month";
     *  - if less than the planned extra was paid, the missing part is spread over the remaining
     *    periods so the planned payoff date stays the same whenever possible;
     *  - if more than planned was paid, future extra stays the same and the debt closes earlier;
     *  - if the early payment is skipped on the very last planned period, the date cannot be kept
     *    and targetShifted=true is returned.
     */
    fun applyPayment(state: CreditPlanState, earlyInput: Long): CreditPaymentOutcome {
        val defaults = paymentDefaults(state)
        val early = earlyInput.coerceIn(0L, defaults.maxEarly)
        val mandatory = defaults.mandatoryPaid
        val interest = defaults.interest
        val total = mandatory + early
        val balanceBefore = state.balance
        val balanceAfter = (balanceBefore + interest - total).coerceAtLeast(0L)
        val principalPaid = total - interest
        val paidAfter = state.paidPeriods + 1
        val oldTargetDate = state.plannedPayoffDate
            ?: throw IllegalArgumentException("Некорректная дата закрытия кредита")

        if (balanceAfter <= 0L) {
            return CreditPaymentOutcome(
                dueDate = defaults.dueDate,
                interest = interest,
                mandatoryPaid = mandatory,
                earlyPaid = early,
                totalPaid = total,
                principalPaid = principalPaid,
                balanceBefore = balanceBefore,
                balanceAfter = 0L,
                paidPeriodsBefore = state.paidPeriods,
                closed = true,
                targetShifted = false,
                oldTargetDate = oldTargetDate,
                newPlannedExtra = 0L,
                newTargetPeriods = 0,
                newTargetDate = null,
                newState = state.copy(
                    balance = 0L,
                    plannedExtra = 0L,
                    paidPeriods = paidAfter,
                    targetPeriods = 0
                )
            )
        }

        val remainingAfter = state.targetPeriods - 1
        val candidateExtra: Long
        val newPlannedExtra: Long
        val newTargetPeriods: Int
        var shifted = false
        var newTargetDate: LocalDate

        if (early < state.plannedExtra && remainingAfter > 0) {
            // The early payment was reduced: redistribute the missing part over the remaining periods.
            var extra = requiredExtra(
                balance = balanceAfter,
                annualRateBp = state.annualRateBp,
                mandatoryPayment = state.mandatoryPayment,
                periods = remainingAfter
            )
            var sim = simulate(
                state.copy(
                    balance = balanceAfter,
                    plannedExtra = extra,
                    paidPeriods = paidAfter
                )
            )
            // Rounding safety: one extra kopeck is enough even in pathological cases.
            if (sim == null) {
                extra += 1L
                sim = simulate(state.copy(balance = balanceAfter, plannedExtra = extra, paidPeriods = paidAfter))
            }
            checkNotNull(sim) { "Не удалось пересчитать график после пропуска досрочного платежа" }
            candidateExtra = extra
            newPlannedExtra = extra
            newTargetPeriods = sim.periods
            newTargetDate = state.anchorDate.plusMonths((paidAfter + newTargetPeriods - 1).toLong())
            // With the required extra the target is kept (or even becomes earlier due to rounding).
            if (newTargetDate.isAfter(oldTargetDate)) {
                // Defensive fallback, should not happen with correct rounding.
                shifted = true
            }
        } else if (early < state.plannedExtra && remainingAfter <= 0) {
            // Skipped on the last planned payment: there is nothing left to spread it over.
            var extra = state.plannedExtra
            var sim = simulate(state.copy(balance = balanceAfter, plannedExtra = extra, paidPeriods = paidAfter))
            if (sim == null) {
                extra = maxOf(extra, requiredExtra(balanceAfter, state.annualRateBp, state.mandatoryPayment, 1))
                sim = simulate(state.copy(balance = balanceAfter, plannedExtra = extra, paidPeriods = paidAfter))
            }
            checkNotNull(sim) { "Не удалось пересчитать график после пропуска досрочного платежа" }
            candidateExtra = extra
            newPlannedExtra = extra
            newTargetPeriods = sim.periods
            newTargetDate = state.anchorDate.plusMonths((paidAfter + newTargetPeriods - 1).toLong())
            shifted = newTargetDate.isAfter(oldTargetDate)
        } else {
            // Paid as planned or more than planned: keep the planned extra and recalculate the date.
            val extra = state.plannedExtra
            val candidate = state.copy(balance = balanceAfter, plannedExtra = extra, paidPeriods = paidAfter)
            val sim = simulate(candidate)
                ?: throw IllegalArgumentException(
                    "После платежа остаток не закрывается при текущем плане. Увеличьте досрочный платёж."
                )
            candidateExtra = extra
            newPlannedExtra = extra
            newTargetPeriods = sim.periods
            newTargetDate = state.anchorDate.plusMonths((paidAfter + newTargetPeriods - 1).toLong())
            if (newTargetDate.isAfter(oldTargetDate)) shifted = true
        }

        // candidateExtra is kept for clarity; the newState carries the same values.
        check(candidateExtra >= 0L)
        val newState = state.copy(
            balance = balanceAfter,
            plannedExtra = newPlannedExtra,
            paidPeriods = paidAfter,
            targetPeriods = newTargetPeriods
        )
        return CreditPaymentOutcome(
            dueDate = defaults.dueDate,
            interest = interest,
            mandatoryPaid = mandatory,
            earlyPaid = early,
            totalPaid = total,
            principalPaid = principalPaid,
            balanceBefore = balanceBefore,
            balanceAfter = balanceAfter,
            paidPeriodsBefore = state.paidPeriods,
            closed = false,
            targetShifted = shifted,
            oldTargetDate = oldTargetDate,
            newPlannedExtra = newPlannedExtra,
            newTargetPeriods = newTargetPeriods,
            newTargetDate = newTargetDate,
            newState = newState
        )
    }
}
