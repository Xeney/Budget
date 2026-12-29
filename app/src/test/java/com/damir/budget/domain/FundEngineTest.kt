package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FundEngineTest {
    private fun rule(
        id: Long = 1L,
        amount: Long = 7_000_000L,
        due: LocalDate = LocalDate.of(2026, 1, 15),
        recurrence: Recurrence = Recurrence.YEARLY
    ) = PayoutSpec(id, 1L, "Обучение", amount, due, recurrence)

    @Test
    fun `yearly occurrence moves to next year after payment`() {
        val r = rule()
        val first = FundEngine.nextOccurrence(r, emptySet())!!
        assertEquals(LocalDate.of(2026, 1, 15), first.dueDate)
        val next = FundEngine.nextOccurrence(r, setOf(LocalDate.of(2026, 1, 15)))!!
        assertEquals(LocalDate.of(2027, 1, 15), next.dueDate)
        val third = FundEngine.nextOccurrence(
            r, setOf(LocalDate.of(2026, 1, 15), LocalDate.of(2027, 1, 15))
        )!!
        assertEquals(LocalDate.of(2028, 1, 15), third.dueDate)
    }

    @Test
    fun `monthly occurrence is anchored to day 31`() {
        val r = rule(due = LocalDate.of(2026, 1, 31), recurrence = Recurrence.MONTHLY)
        assertEquals(LocalDate.of(2026, 2, 28), FundEngine.nextOccurrence(r, setOf(LocalDate.of(2026, 1, 31)))!!.dueDate)
        assertEquals(
            LocalDate.of(2026, 3, 31),
            FundEngine.nextOccurrence(
                r, setOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28))
            )!!.dueDate
        )
    }

    @Test
    fun `one-time payout disappears after payment`() {
        val r = rule(recurrence = Recurrence.NONE)
        assertEquals(LocalDate.of(2026, 1, 15), FundEngine.nextOccurrence(r, emptySet())!!.dueDate)
        assertNull(FundEngine.nextOccurrence(r, setOf(LocalDate.of(2026, 1, 15))))
    }

    @Test
    fun `two education payouts per year are both listed`() {
        val jan = rule(id = 1, due = LocalDate.of(2027, 1, 15))
        val aug = rule(id = 2, due = LocalDate.of(2026, 8, 15))
        val upcoming = FundEngine.upcoming(listOf(jan, aug), emptyMap())
        assertEquals(2, upcoming.size)
        assertEquals(LocalDate.of(2026, 8, 15), upcoming[0].dueDate)
        assertEquals(LocalDate.of(2027, 1, 15), upcoming[1].dueDate)
    }

    @Test
    fun `monthly need uses nearest payout and carries excess forward`() {
        val r = rule(due = LocalDate.of(2026, 8, 15))
        val today = LocalDate.of(2026, 1, 20)
        val occ = FundEngine.upcoming(listOf(r), emptyMap())
        val plan = FundEngine.plan(2_000_000L, occ, today)
        assertEquals(5_000_000L, plan.shortfall)
        assertEquals(7, plan.monthsLeft)
        // 50 000 / 7 = 7 142,857... -> 7 142,86
        assertEquals(714286L, plan.monthlyNeed)
        assertFalse(plan.isOverdue)
        assertEquals(2_000_000f / 7_000_000f, plan.progress, 0.0001f)

        // Fully funded nearest payout -> no monthly need; excess stays in the fund for the next one.
        val full = FundEngine.plan(7_500_000L, occ, today)
        assertEquals(0L, full.shortfall)
        assertEquals(0L, full.monthlyNeed)
        assertEquals(1f, full.progress, 0.0001f)
    }

    @Test
    fun `overdue payout requires full shortfall now`() {
        val r = rule(due = LocalDate.of(2026, 1, 15))
        val plan = FundEngine.plan(1_000_000L, FundEngine.upcoming(listOf(r), emptyMap()), LocalDate.of(2026, 1, 20))
        assertEquals(1, plan.monthsLeft)
        assertEquals(6_000_000L, plan.monthlyNeed)
        assertTrue(plan.isOverdue)
    }

    @Test
    fun `paid occurrence switches need to next anniversary`() {
        val r = rule(due = LocalDate.of(2026, 1, 15), amount = 7_000_000L)
        val today = LocalDate.of(2026, 1, 20)
        val next = FundEngine.upcoming(listOf(r), mapOf(1L to setOf(LocalDate.of(2026, 1, 15))))
        val plan = FundEngine.plan(0L, next, today)
        assertEquals(LocalDate.of(2027, 1, 15), plan.nearest!!.dueDate)
        assertEquals(12, plan.monthsLeft)
        val expected = FundEngine.ceilDiv(7_000_000L, 12L)
        assertEquals(expected, plan.monthlyNeed)
    }
}
