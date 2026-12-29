package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PersonDebtEngineTest {
    private val jan15 = LocalDate.of(2026, 1, 15)

    private fun state(
        principal: Long = 12_000_000L,
        rate: Long = 0L,
        mode: PersonDebtMode = PersonDebtMode.ANNUITY,
        next: LocalDate = LocalDate.of(2026, 1, 31),
        end: LocalDate = LocalDate.of(2026, 12, 31),
        start: LocalDate = LocalDate.of(2026, 1, 1)
    ) = PersonDebtState(principal, rate, mode, next, end, start, next.dayOfMonth)

    @Test
    fun `zero interest annuity gives equal payments and closes on end date`() {
        val s = state()
        val projection = PersonDebtEngine.projection(s, today = LocalDate.of(2026, 1, 1))
        assertEquals(12, projection.rows.size)
        assertEquals(LocalDate.of(2026, 12, 31), projection.payoffDate)
        assertTrue(projection.rows.all { it.payment == 1_000_000L })
        assertEquals(0L, projection.totalInterest)
        assertEquals(12_000_000L, projection.totalPayments)
        assertEquals(0L, projection.rows.last().balanceAfter)
        // January date is anchored to 31, February is clamped to 28, March is 31 again.
        assertEquals(LocalDate.of(2026, 1, 31), projection.rows[0].dueDate)
        assertEquals(LocalDate.of(2026, 2, 28), projection.rows[1].dueDate)
        assertEquals(LocalDate.of(2026, 3, 31), projection.rows[2].dueDate)
        assertEquals(LocalDate.of(2026, 12, 31), projection.rows[11].dueDate)
    }

    @Test
    fun `annuity with interest uses standard formula and pays off in term`() {
        val s = state(principal = 10_000_000L, rate = 1200L, next = jan15, end = LocalDate.of(2026, 6, 15))
        val projection = PersonDebtEngine.projection(s)
        assertEquals(6, projection.rows.size)
        // A for 100 000 ₽, 12% годовых, 6 месяцев = 17 254,84 ₽
        assertEquals(1_725_484L, projection.rows.first().payment)
        assertEquals(100_000L, projection.rows.first().interest)
        assertEquals(0L, projection.rows.last().balanceAfter)
        assertEquals(LocalDate.of(2026, 6, 15), projection.payoffDate)
        assertTrue(projection.totalInterest > 300_000L)
        // Every row before the last must have a positive principal part.
        assertTrue(projection.rows.dropLast(1).all { it.principal > 0L })
    }

    @Test
    fun `regular payment advances dates and preserves end date`() {
        val s = state()
        val out = PersonDebtEngine.applyPayment(s, 1_000_000L, jan15)
        assertFalse(out.closed)
        assertEquals(11_000_000L, out.principalAfter)
        assertEquals(LocalDate.of(2026, 2, 28), out.newState.nextPaymentDate)
        val next = PersonDebtEngine.paymentDefaults(out.newState, today = LocalDate.of(2026, 1, 15))
        assertEquals(LocalDate.of(2026, 2, 28), next.dueDate)
        assertEquals(11, next.periodsRemaining)
        assertEquals(1_000_000L, next.scheduledPayment) // 110 000 / 11
        // After February, March is 31 again.
        val feb = PersonDebtEngine.applyPayment(out.newState, 1_000_000L, LocalDate.of(2026, 2, 28))
        assertEquals(LocalDate.of(2026, 3, 31), feb.newState.nextPaymentDate)
    }

    @Test
    fun `partial payment raises next payment while keeping the end date`() {
        val s = state()
        val out = PersonDebtEngine.applyPayment(s, 500_000L, jan15)
        assertFalse(out.closed)
        assertEquals(11_500_000L, out.principalAfter)
        val defaults = PersonDebtEngine.paymentDefaults(out.newState)
        assertEquals(11, defaults.periodsRemaining)
        // 115 000 / 11 = 10 454,55
        assertEquals(1_045_455L, defaults.scheduledPayment)
        val projection = PersonDebtEngine.projection(out.newState)
        assertEquals(LocalDate.of(2026, 12, 31), projection.payoffDate)
        assertEquals(11, projection.rows.size)
    }

    @Test
    fun `interest is capitalised when payment is below interest`() {
        val s = state(principal = 10_000_000L, rate = 1200L, next = jan15, end = LocalDate.of(2026, 6, 15))
        val defaults = PersonDebtEngine.paymentDefaults(s, jan15)
        assertEquals(100_000L, defaults.interestNow)
        val out = PersonDebtEngine.applyPayment(s, 50_000L, jan15)
        assertFalse(out.closed)
        assertEquals(50_000L, out.interestPart)
        assertEquals(0L, out.principalPart)
        assertEquals(10_050_000L, out.principalAfter)
        val next = PersonDebtEngine.paymentDefaults(out.newState)
        // 100 500 ₽ * 12% / 12 = 1 005 ₽
        assertEquals(100_500L, next.interestNow)
        assertEquals(LocalDate.of(2026, 6, 15), PersonDebtEngine.projection(out.newState).payoffDate)
    }

    @Test
    fun `overpayment reduces future payments but not end date`() {
        val s = state()
        val out = PersonDebtEngine.applyPayment(s, 2_000_000L, jan15)
        assertEquals(10_000_000L, out.principalAfter)
        assertEquals(LocalDate.of(2026, 12, 31), PersonDebtEngine.projection(out.newState).payoffDate)
        val defaults = PersonDebtEngine.paymentDefaults(out.newState)
        assertEquals(909_091L, defaults.scheduledPayment) // 100 000 / 11
    }

    @Test
    fun `full payment closes the debt`() {
        val s = state(principal = 10_000_000L, rate = 1200L, next = jan15, end = LocalDate.of(2026, 6, 15))
        val defaults = PersonDebtEngine.paymentDefaults(s, jan15)
        val out = PersonDebtEngine.applyPayment(s, defaults.maxPayment, jan15)
        assertTrue(out.closed)
        assertEquals(0L, out.principalAfter)
        assertEquals(s.nextPaymentDate, out.nextDateBefore)
    }

    @Test
    fun `underpaid final period becomes overdue and keeps accruing monthly interest`() {
        val s = state(principal = 10_000L, rate = 0L, next = jan15, end = LocalDate.of(2026, 1, 15))
        val out = PersonDebtEngine.applyPayment(s, 5_000L, jan15)
        assertFalse(out.closed)
        assertEquals(5_000L, out.principalAfter)
        assertTrue(out.newState.nextPaymentDate.isAfter(s.endDate))
        val defaults = PersonDebtEngine.paymentDefaults(out.newState, today = LocalDate.of(2026, 2, 1))
        assertTrue(defaults.isOverdue)
        assertEquals(5_000L, defaults.scheduledPayment)
        val finish = PersonDebtEngine.applyPayment(out.newState, 5_000L, LocalDate.of(2026, 2, 1))
        assertTrue(finish.closed)
    }

    @Test
    fun `final due date is used even when it is earlier than the regular payment day`() {
        val s = state(principal = 30_000L, rate = 0L, next = jan15, end = LocalDate.of(2026, 3, 10))
        val projection = PersonDebtEngine.projection(s)
        assertEquals(3, projection.rows.size)
        assertEquals(listOf(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 15), LocalDate.of(2026, 3, 10)), projection.rows.map { it.dueDate })
        val out = PersonDebtEngine.applyPayment(s, 10_000L, jan15)
        assertEquals(LocalDate.of(2026, 2, 15), out.newState.nextPaymentDate)
        val out2 = PersonDebtEngine.applyPayment(out.newState, 10_000L, LocalDate.of(2026, 2, 15))
        assertEquals(LocalDate.of(2026, 3, 10), out2.newState.nextPaymentDate)
        val finalDefaults = PersonDebtEngine.paymentDefaults(out2.newState)
        assertTrue(finalDefaults.isFinalPeriod)
        assertEquals(LocalDate.of(2026, 3, 10), finalDefaults.dueDate)
        assertEquals(10_000L, finalDefaults.maxPayment)
        assertTrue(finalDefaults.isFinalPeriod)
    }

    @Test
    fun `end of month before regular day becomes a single final payment`() {
        val s = state(principal = 20_000L, rate = 0L, next = LocalDate.of(2026, 1, 31), end = LocalDate.of(2026, 2, 15))
        val projection = PersonDebtEngine.projection(s)
        assertEquals(listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 15)), projection.rows.map { it.dueDate })
        val out = PersonDebtEngine.applyPayment(s, 10_000L, LocalDate.of(2026, 1, 31))
        assertEquals(LocalDate.of(2026, 2, 15), out.newState.nextPaymentDate)
    }

    @Test
    fun `interest only schedule pays interest monthly and principal at the end`() {
        val s = state(
            principal = 10_000_000L, rate = 2400L, mode = PersonDebtMode.INTEREST_ONLY,
            next = jan15, end = LocalDate.of(2026, 6, 15)
        )
        val projection = PersonDebtEngine.projection(s)
        assertEquals(6, projection.rows.size)
        assertEquals(200_000L, projection.rows.first().payment)
        assertEquals(0L, projection.rows.first().principal)
        assertEquals(10_000_000L, projection.rows[0].balanceAfter)
        assertEquals(10_200_000L, projection.rows.last().payment)
        assertEquals(0L, projection.rows.last().balanceAfter)
        assertEquals(1_200_000L, projection.totalInterest)

        val defaults = PersonDebtEngine.paymentDefaults(s, jan15)
        assertEquals(200_000L, defaults.scheduledPayment)
        val regular = PersonDebtEngine.applyPayment(s, 200_000L, jan15)
        assertEquals(10_000_000L, regular.principalAfter)
        assertEquals(LocalDate.of(2026, 2, 15), regular.newState.nextPaymentDate)

        // Extra above interest reduces principal and future interest.
        val extra = PersonDebtEngine.applyPayment(s, 1_200_000L, jan15)
        assertEquals(9_000_000L, extra.principalAfter)
        assertEquals(180_000L, PersonDebtEngine.paymentDefaults(extra.newState).interestNow)
    }

    @Test
    fun `at end mode uses simple interest by days and pays off early for less`() {
        val s = PersonDebtState(
            principal = 10_000_000L,
            annualRateBp = 1200L,
            mode = PersonDebtMode.AT_END,
            nextPaymentDate = LocalDate.of(2026, 7, 1),
            endDate = LocalDate.of(2026, 7, 1),
            startDate = LocalDate.of(2026, 1, 1),
            paymentDay = 1
        )
        val projection = PersonDebtEngine.projection(s, today = LocalDate.of(2026, 1, 1))
        assertEquals(1, projection.rows.size)
        assertEquals(595_068L, projection.rows.first().interest)
        assertEquals(10_595_068L, projection.rows.first().payment)
        assertEquals(LocalDate.of(2026, 7, 1), projection.payoffDate)

        // Paid on the start date: no interest.
        val early = PersonDebtEngine.applyPayment(s, 10_000_000L, LocalDate.of(2026, 1, 1))
        assertTrue(early.closed)
        assertEquals(0L, early.interestPart)
        assertEquals(10_000_000L, early.principalPart)

        // Paid on the end date.
        val onTime = PersonDebtEngine.applyPayment(s, PersonDebtEngine.payoffAt(s, LocalDate.of(2026, 7, 1)), LocalDate.of(2026, 7, 1))
        assertTrue(onTime.closed)
        assertEquals(595_068L, onTime.interestPart)
        assertEquals(10_595_068L, onTime.amount)
    }

    @Test
    fun `overdue at end mode keeps adding simple interest`() {
        val s = PersonDebtState(
            principal = 10_000_000L, annualRateBp = 1200L, mode = PersonDebtMode.AT_END,
            nextPaymentDate = LocalDate.of(2026, 7, 1), endDate = LocalDate.of(2026, 7, 1),
            startDate = LocalDate.of(2026, 1, 1), paymentDay = 1
        )
        val lateDate = LocalDate.of(2026, 8, 1) // +31 days
        val payoff = PersonDebtEngine.payoffAt(s, lateDate)
        assertTrue(payoff > 10_500_000L)
        val out = PersonDebtEngine.applyPayment(s, payoff, lateDate)
        assertTrue(out.closed)
        assertTrue(out.wasOverdue)
    }
}
