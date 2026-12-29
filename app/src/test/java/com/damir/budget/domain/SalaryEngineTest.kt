package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SalaryEngineTest {
    private val schedule = SalarySchedule(expectedAmount = 10_000_000L, dayOfMonth = 5, enabled = true)

    @Test
    fun `salary is pending only after payday and until resolved`() {
        assertFalse(SalaryEngine.isPending(schedule, LocalDate.of(2026, 1, 4), emptySet(), emptySet()))
        assertTrue(SalaryEngine.isPending(schedule, LocalDate.of(2026, 1, 5), emptySet(), emptySet()))
        assertTrue(SalaryEngine.isPending(schedule, LocalDate.of(2026, 1, 20), emptySet(), emptySet()))
        assertFalse(SalaryEngine.isPending(schedule, LocalDate.of(2026, 1, 5), setOf("2026-01"), emptySet()))
        assertFalse(SalaryEngine.isPending(schedule, LocalDate.of(2026, 1, 5), emptySet(), setOf("2026-01")))
        // Next month asks again.
        assertTrue(SalaryEngine.isPending(schedule, LocalDate.of(2026, 2, 5), setOf("2026-01"), emptySet()))
    }

    @Test
    fun `disabled or zero schedule never asks`() {
        assertFalse(SalaryEngine.isPending(schedule.copy(enabled = false), LocalDate.of(2026, 1, 5), emptySet(), emptySet()))
        assertFalse(SalaryEngine.isPending(schedule.copy(expectedAmount = 0), LocalDate.of(2026, 1, 5), emptySet(), emptySet()))
    }

    @Test
    fun `day 31 is clamped to the end of a short month`() {
        val s = schedule.copy(dayOfMonth = 31)
        assertEquals(LocalDate.of(2026, 2, 28), SalaryEngine.dueDateFor(YearMonth.of(2026, 2), 31))
        assertFalse(SalaryEngine.isPending(s, LocalDate.of(2026, 2, 27), emptySet(), emptySet()))
        assertTrue(SalaryEngine.isPending(s, LocalDate.of(2026, 2, 28), emptySet(), emptySet()))
        assertEquals(LocalDate.of(2029, 2, 28), SalaryEngine.dueDateFor(YearMonth.of(2029, 2), 31))
    }

    @Test
    fun `next ask date is upcoming payday or next month`() {
        assertEquals(LocalDate.of(2026, 1, 5), SalaryEngine.nextAskDate(schedule, LocalDate.of(2026, 1, 2)))
        assertEquals(LocalDate.of(2026, 2, 5), SalaryEngine.nextAskDate(schedule, LocalDate.of(2026, 1, 5)))
        assertEquals(LocalDate.of(2026, 2, 5), SalaryEngine.nextAskDate(schedule, LocalDate.of(2026, 1, 20)))
    }

    @Test
    fun `month keys round trip`() {
        val ym = YearMonth.of(2026, 7)
        assertEquals("2026-07", SalaryEngine.monthKey(ym))
        assertEquals(ym, SalaryEngine.yearMonthFromKey("2026-07"))
    }
}
