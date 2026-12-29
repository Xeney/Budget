package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.RoundingMode

class MoneyTest {
    @Test
    fun `parses russian amounts`() {
        assertEquals(123456L, Money.parseKopecks("1 234,56"))
        assertEquals(123450L, Money.parseKopecks("1234,5"))
        assertEquals(123400L, Money.parseKopecks("1234"))
        assertEquals(123456L, Money.parseKopecks("1234.56"))
        assertEquals(5L, Money.parseKopecks("0,05"))
        assertNull(Money.parseKopecks("abc"))
        assertNull(Money.parseKopecks("12,345"))
        assertNull(Money.parseKopecks("-10"))
        assertNull(Money.parseKopecks(""))
    }

    @Test
    fun `formats amounts`() {
        assertEquals("1\u00A0234,56\u00A0₽", Money.format(123456L))
        assertEquals("1\u00A0234\u00A0₽", Money.format(123400L))
        assertEquals("−500\u00A0₽", Money.format(-50000L))
        assertEquals("0,05\u00A0₽", Money.format(5L))
        assertEquals("1234.56", Money.decimalString(123456L))
        assertEquals("-12.00", Money.decimalString(-1200L))
        assertEquals("1234,5", Money.toInput(123450L))
    }

    @Test
    fun `parses rates`() {
        assertEquals(1250L, Money.bpFromPercentInput("12,5"))
        assertEquals(1200L, Money.bpFromPercentInput("12"))
        assertEquals(50L, Money.bpFromPercentInput("0.5"))
        assertNull(Money.bpFromPercentInput("abc"))
        assertNull(Money.bpFromPercentInput("12,345"))
        assertEquals("12,5%", Money.formatRate(1250L))
        assertEquals("12%", Money.formatRate(1200L))
    }

    @Test
    fun `annuity standard case`() {
        assertEquals(888488L, Money.annuityPayment(10_000_000L, 1200L, 12))
        assertEquals(1000000L, Money.annuityPayment(12_000_000L, 0L, 12))
        // Один месяц по 12% годовых: 100 000 ₽ + 1% = 101 000 ₽
        assertEquals(10_100_000L, Money.annuityPayment(10_000_000L, 1200L, 1))
    }

    @Test
    fun `monthly and simple interest`() {
        assertEquals(100000L, Money.monthlyInterest(10_000_000L, 1200L))
        assertEquals(0L, Money.monthlyInterest(10_000_000L, 0L))
        // 100 000 ₽, 12% годовых, 181 день = 5 950,68 ₽
        assertEquals(595068L, Money.simpleInterest(10_000_000L, 1200L, 181))
        // високосный год не меняется: база 365 дней
        assertEquals(0L, Money.simpleInterest(10_000_000L, 1200L, 0))
    }

    @Test
    fun `ceiling annuity is never lower than exact`() {
        val ceil = Money.annuityPayment(10_000_000L, 1200L, 7, RoundingMode.CEILING)
        val half = Money.annuityPayment(10_000_000L, 1200L, 7, RoundingMode.HALF_UP)
        assertEquals(true, ceil >= half)
        assertEquals(true, (ceil - half) in 0..2)
    }
}
