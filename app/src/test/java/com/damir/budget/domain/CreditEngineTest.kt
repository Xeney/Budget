package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CreditEngineTest {
    private val jan15 = LocalDate.of(2026, 1, 15)

    private fun State(extra: Long = 3000_00L): CreditPlanState =
        CreditEngine.newState(
            balance = 10_000_000L,
            annualRateBp = 1200L,
            mandatoryPayment = 888488L,
            plannedExtra = extra,
            anchorDate = jan15
        )

    @Test
    fun `zero interest credit closes exactly in term`() {
        val state = CreditEngine.newState(
            balance = 12_000_000L,
            annualRateBp = 0L,
            mandatoryPayment = 500000L,
            plannedExtra = 500000L,
            anchorDate = jan15
        )
        assertEquals(12, state.targetPeriods)
        assertEquals(LocalDate.of(2026, 12, 15), state.plannedPayoffDate)
        val projection = CreditEngine.simulate(state)!!
        assertEquals(12, projection.periods)
        assertEquals(12_000_000L, projection.totalPayments)
        assertEquals(0L, projection.totalInterest)
        assertEquals(0L, projection.rows.last().balanceAfter)
        assertEquals(LocalDate.of(2026, 12, 15), projection.payoffDate)
    }

    @Test
    fun `planned extra shortens payoff date`() {
        val withoutExtra = CreditEngine.newState(
            balance = 10_000_000L, annualRateBp = 1200L,
            mandatoryPayment = 888488L, plannedExtra = 0L, anchorDate = jan15
        )
        val withExtra = State(extra = 3000_00L)
        assertEquals(12, withoutExtra.targetPeriods)
        assertTrue(withExtra.targetPeriods < 12)
        assertTrue(withExtra.plannedPayoffDate!!.isBefore(withoutExtra.plannedPayoffDate!!))
        val projection = CreditEngine.simulate(withExtra)!!
        assertTrue(projection.totalInterest < CreditEngine.simulate(withoutExtra)!!.totalInterest)
    }

    @Test
    fun `skipping early payment with zero interest preserves the payoff date`() {
        val initial = CreditEngine.newState(
            balance = 12_000_000L, annualRateBp = 0L,
            mandatoryPayment = 500000L, plannedExtra = 500000L, anchorDate = jan15
        )
        val oldDate = initial.plannedPayoffDate!!
        val outcome = CreditEngine.applyPayment(initial, earlyInput = 0L)

        assertFalse(outcome.closed)
        assertFalse(outcome.targetShifted)
        assertEquals(oldDate, outcome.newTargetDate)
        assertEquals(11, outcome.newTargetPeriods)
        assertEquals(11_500_000L, outcome.newState.balance)
        // (115 000 ₽ / 11) - 5 000 ₽ = 5 454,55 ₽
        assertEquals(545455L, outcome.newPlannedExtra)
        assertEquals(initial.paidPeriods + 1, outcome.newState.paidPeriods)

        // If the user keeps paying the new planned amount, the debt closes on the original date.
        var state = outcome.newState
        var last: CreditPaymentOutcome? = null
        var guard = 0
        while (state.balance > 0 && guard < 50) {
            val defaults = CreditEngine.paymentDefaults(state)
            last = CreditEngine.applyPayment(state, defaults.plannedEarly)
            state = last.newState
            guard++
        }
        assertEquals(0L, state.balance)
        assertEquals(oldDate, last!!.dueDate)
        assertEquals(initial.targetPeriods, 1 + guard)
    }

    @Test
    fun `skipping early payment with interest preserves the payoff date`() {
        val initial = State()
        val oldDate = initial.plannedPayoffDate!!
        val oldPeriods = initial.targetPeriods
        val oldExtra = initial.plannedExtra

        val outcome = CreditEngine.applyPayment(initial, earlyInput = 0L)

        assertFalse(outcome.closed)
        assertFalse(outcome.targetShifted)
        assertEquals(oldDate, outcome.newTargetDate)
        assertEquals(oldPeriods - 1, outcome.newTargetPeriods)
        assertTrue(outcome.newPlannedExtra > oldExtra)
        assertEquals(outcome.newPlannedExtra, outcome.newState.plannedExtra)

        // Pay the recalculated planned amount each month and check the closing date.
        var state = outcome.newState
        var lastPayment: CreditPaymentOutcome? = null
        var guard = 0
        while (state.balance > 0 && guard++ < 100) {
            val defaults = CreditEngine.paymentDefaults(state)
            lastPayment = CreditEngine.applyPayment(state, defaults.plannedEarly)
            state = lastPayment.newState
        }
        assertTrue(guard < 100)
        assertEquals(oldDate, lastPayment!!.dueDate)
        assertEquals(1 + guard, initial.targetPeriods)
        assertEquals(initial.targetPeriods, 1 + guard)
    }

    @Test
    fun `skipping early on the last planned payment moves the date`() {
        var state = CreditEngine.newState(
            balance = 12_000_000L, annualRateBp = 0L,
            mandatoryPayment = 500000L, plannedExtra = 500000L, anchorDate = jan15
        )
        val oldDate = state.plannedPayoffDate!!
        // Pay 11 periods on plan.
        repeat(11) {
            state = CreditEngine.applyPayment(state, CreditEngine.paymentDefaults(state).plannedEarly).newState
        }
        assertEquals(1, state.targetPeriods)
        assertEquals(10_000_00L, state.balance)
        val outcome = CreditEngine.applyPayment(state, earlyInput = 0L)
        assertFalse(outcome.closed)
        assertTrue(outcome.targetShifted)
        assertTrue(outcome.newTargetDate!!.isAfter(oldDate))
        assertEquals(5_000_00L, outcome.newState.balance)

        // Finish next month.
        val finish = CreditEngine.applyPayment(outcome.newState, CreditEngine.paymentDefaults(outcome.newState).plannedEarly)
        assertTrue(finish.closed)
        assertEquals(LocalDate.of(2027, 1, 15), finish.dueDate)
    }

    @Test
    fun `extra payment shortens the term`() {
        val initial = CreditEngine.newState(
            balance = 12_000_000L, annualRateBp = 0L,
            mandatoryPayment = 500000L, plannedExtra = 500000L, anchorDate = jan15
        )
        val oldDate = initial.plannedPayoffDate!!
        val outcome = CreditEngine.applyPayment(initial, earlyInput = 2000_000L)
        assertFalse(outcome.closed)
        assertEquals(9_500_000L, outcome.newState.balance)
        assertEquals(10, outcome.newTargetPeriods)
        assertEquals(LocalDate.of(2026, 11, 15), outcome.newTargetDate)
        assertTrue(outcome.newTargetDate!!.isBefore(oldDate))
        assertEquals(500000L, outcome.newPlannedExtra)
    }

    @Test
    fun `maximum early payment closes the credit`() {
        val initial = State()
        val defaults = CreditEngine.paymentDefaults(initial)
        val outcome = CreditEngine.applyPayment(initial, earlyInput = defaults.maxEarly)
        assertTrue(outcome.closed)
        assertEquals(0L, outcome.newState.balance)
        assertEquals(0L, outcome.balanceAfter)
        assertNull(outcome.newTargetDate)
        assertEquals(0, outcome.newTargetPeriods)
        assertEquals(0L, outcome.newPlannedExtra)
    }

    @Test
    fun `partial early payment is distributed over remaining months`() {
        val initial = CreditEngine.newState(
            balance = 12_000_000L, annualRateBp = 0L,
            mandatoryPayment = 500000L, plannedExtra = 500000L, anchorDate = jan15
        )
        val outcome = CreditEngine.applyPayment(initial, earlyInput = 300000L)
        assertFalse(outcome.closed)
        assertFalse(outcome.targetShifted)
        assertEquals(initial.plannedPayoffDate, outcome.newTargetDate)
        // 120 000 − 5 000 (обязательный) − 3 000 (досрочный) = 112 000 ₽
        assertEquals(11_200_000L, outcome.newState.balance)
        // (112 000 / 11) = 10 181,82 ₽; минус 5 000 ₽ = 5 181,82 ₽
        assertEquals(518182L, outcome.newPlannedExtra)
    }

    @Test
    fun `with target periods and with extra recalculate correctly`() {
        val base = CreditEngine.newState(
            balance = 12_000_000L, annualRateBp = 0L,
            mandatoryPayment = 500000L, plannedExtra = 0L, anchorDate = jan15
        )
        val faster = CreditEngine.withTargetPeriods(base, 10)
        assertEquals(10, faster.targetPeriods)
        assertEquals(700000L, faster.plannedExtra)
        assertEquals(LocalDate.of(2026, 10, 15), faster.plannedPayoffDate)

        val extra = CreditEngine.withTargetPeriods(base, 6)
        assertEquals(6, extra.targetPeriods)
        assertEquals(1500000L, extra.plannedExtra)

        val slower = CreditEngine.withExtra(base, 500000L)
        assertEquals(12, slower.targetPeriods)
        assertEquals(500000L, slower.plannedExtra)
    }

    @Test
    fun `skip on the final payment without extra keeps balance decreasing`() {
        // Mandatory is below monthly interest, planned extra makes it work.
        val initial = CreditEngine.newState(
            balance = 10_000_000L, annualRateBp = 1200L,
            mandatoryPayment = 50000L, plannedExtra = 300000L, anchorDate = jan15
        )
        val outcome = CreditEngine.applyPayment(initial, 0L)
        assertFalse(outcome.closed)
        assertNotNull(outcome.newTargetDate)
        // Required future extra must at least make the schedule valid.
        assertNotNull(CreditEngine.simulate(outcome.newState))
        assertTrue(outcome.newPlannedExtra > initial.plannedExtra)
    }

    @Test
    fun `payments that never cover interest are rejected`() {
        var error = false
        try {
            CreditEngine.newState(
                balance = 10_000_000L, annualRateBp = 1200L,
                mandatoryPayment = 50000L, plannedExtra = 50000L, anchorDate = jan15
            )
        } catch (e: IllegalArgumentException) {
            error = true
        }
        assertTrue(error)
    }

    @Test
    fun `terms editing with new next due date resets anchor`() {
        val state = State()
        val newDate = LocalDate.of(2026, 2, 10)
        val changed = CreditEngine.withTerms(
            state = state,
            balance = state.balance,
            annualRateBp = state.annualRateBp,
            mandatoryPayment = state.mandatoryPayment,
            plannedExtra = state.plannedExtra,
            nextDueDate = newDate
        )
        assertEquals(newDate, changed.nextDueDate)
        assertEquals(0, changed.paidPeriods)
        assertEquals(newDate, CreditEngine.simulate(changed)!!.rows.first().dueDate)
    }
}
