package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DatesTest {
    @Test
    fun `months until due`() {
        val due = LocalDate.of(2026, 8, 15)
        assertEquals(7, Dates.monthsUntil(LocalDate.of(2026, 1, 20), due))
        assertEquals(7, Dates.monthsUntil(LocalDate.of(2026, 1, 15), due))
        assertEquals(1, Dates.monthsUntil(LocalDate.of(2026, 8, 14), due))
        assertEquals(1, Dates.monthsUntil(LocalDate.of(2026, 8, 15), due))
        assertEquals(1, Dates.monthsUntil(LocalDate.of(2026, 8, 20), due))
        assertEquals(1, Dates.monthsUntil(LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 15)))
    }

    @Test
    fun `day 31 is clamped in short months and restored later`() {
        assertEquals(LocalDate.of(2026, 2, 28), Dates.dateInMonth(java.time.YearMonth.of(2026, 2), 31))
        assertEquals(LocalDate.of(2028, 2, 29), Dates.dateInMonth(java.time.YearMonth.of(2028, 2), 31))
        assertEquals(LocalDate.of(2026, 3, 31), Dates.dateInMonth(java.time.YearMonth.of(2026, 3), 31))
        assertEquals(LocalDate.of(2026, 2, 28), Dates.nextMonthly(LocalDate.of(2026, 1, 31), 31))
        assertEquals(LocalDate.of(2026, 3, 31), Dates.nextMonthly(LocalDate.of(2026, 2, 28), 31))
    }

    @Test
    fun `russian date formatting`() {
        assertEquals("15 янв 2027", Dates.format(LocalDate.of(2027, 1, 15)))
        assertEquals("Декабрь 2026", Dates.monthTitle(java.time.YearMonth.of(2026, 12)))
    }
}
