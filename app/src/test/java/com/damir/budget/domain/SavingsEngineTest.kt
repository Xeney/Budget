package com.damir.budget.domain

import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.SavingsGoalEntity
import com.damir.budget.data.SavingsJarEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SavingsEngineTest {
    private fun jar(
        target: Long,
        balance: Long,
        monthly: Long = 0L,
        targetDate: LocalDate? = null,
        archived: Boolean = false
    ) = SavingsJarEntity(
        id = 1L, name = "Отпуск", note = "", targetAmount = target,
        monthlyAmount = monthly, targetDate = targetDate, balance = balance,
        archived = archived, createdAt = 1L
    )

    private fun goals(vararg amounts: Long) = amounts.mapIndexed { index, amount ->
        SavingsGoalEntity(
            id = (index + 1).toLong(), jarId = 1L,
            name = listOf("Квартира", "Билеты", "Еда", "Развлечения", "Пятая")[index],
            amount = amount, orderIndex = index, createdAt = 1L
        )
    }

    @Test
    fun `deposit is split proportionally between goals`() {
        val plan = SavingsEngine.plan(
            jar = jar(target = 100_000_00L, balance = 25_000_00L),
            goals = goals(10_000_00L, 40_000_00L, 30_000_00L, 20_000_00L),
            depositedThisMonth = 0L,
            today = LocalDate.of(2027, 1, 15)
        )
        assertEquals(4, plan.goals.size)
        assertEquals(listOf(2_500_00L, 10_000_00L, 7_500_00L, 5_000_00L), plan.goals.map { it.saved })
        assertEquals(listOf(7_500_00L, 30_000_00L, 22_500_00L, 15_000_00L), plan.goals.map { it.remaining })
        assertTrue(plan.goals.all { kotlin.math.abs(it.progress - 0.25f) < 0.0001f })
        assertEquals(75_000_00L, plan.remaining)
        assertEquals(0L, plan.unallocated)
        assertEquals(0L, plan.overTarget)
        assertFalse(plan.reached)
        assertEquals(0.25f, plan.progress, 0.0001f)
    }

    @Test
    fun `kopeck remainders are distributed exactly`() {
        // 3 goals of 1 kopeck, target 3 kopecks, balance 2 kopecks.
        val plan = SavingsEngine.plan(
            jar = jar(target = 3L, balance = 2L),
            goals = goals(1L, 1L, 1L),
            depositedThisMonth = 0L,
            today = LocalDate.of(2027, 1, 15)
        )
        assertEquals(2L, plan.goals.sumOf { it.saved })
        assertTrue(plan.goals.all { it.saved <= 1L })
        assertEquals(0L, plan.unallocated)
    }

    @Test
    fun `goals below target leave an unallocated share`() {
        val plan = SavingsEngine.plan(
            jar = jar(target = 10_000_00L, balance = 2_000_00L),
            goals = goals(1_000_00L, 4_000_00L),
            depositedThisMonth = 0L,
            today = LocalDate.of(2027, 1, 15)
        )
        assertEquals(listOf(200_00L, 800_00L), plan.goals.map { it.saved })
        assertEquals(1_000_00L, plan.unallocated)
        assertEquals(0L, plan.overTarget)
    }

    @Test
    fun `over target fills all goals and shows the excess separately`() {
        val plan = SavingsEngine.plan(
            jar = jar(target = 10_000_00L, balance = 12_000_00L),
            goals = goals(4_000_00L, 6_000_00L),
            depositedThisMonth = 0L,
            today = LocalDate.of(2027, 1, 15)
        )
        assertEquals(listOf(4_000_00L, 6_000_00L), plan.goals.map { it.saved })
        assertEquals(0L, plan.remaining)
        assertEquals(2_000_00L, plan.overTarget)
        assertEquals(0L, plan.unallocated)
        assertTrue(plan.reached)
        assertEquals(1f, plan.progress, 0.0001f)
        assertTrue(plan.goals.all { it.remaining == 0L && it.progress == 1f })
    }

    @Test
    fun `monthly forecast, deposited amount and required payment for a target date`() {
        val today = LocalDate.of(2027, 1, 15)
        val operations = listOf(
            OperationEntity(
                date = today.withDayOfMonth(3), kind = OpKind.SAVINGS_IN, title = "В копилку",
                amount = 4_000_00L, freeDelta = -4_000_00L, reserveDelta = 4_000_00L, savingsJarId = 1L
            ),
            // Another jar and another month must not be counted.
            OperationEntity(
                date = today.withDayOfMonth(3), kind = OpKind.SAVINGS_IN, title = "В копилку",
                amount = 9_999_00L, freeDelta = -9_999_00L, reserveDelta = 9_999_00L, savingsJarId = 2L
            ),
            OperationEntity(
                date = today.minusMonths(1), kind = OpKind.SAVINGS_IN, title = "В копилку",
                amount = 7_000_00L, freeDelta = -7_000_00L, reserveDelta = 7_000_00L, savingsJarId = 1L
            ),
            OperationEntity(
                date = today.withDayOfMonth(4), kind = OpKind.SAVINGS_OUT, title = "Из копилки",
                amount = 1_000_00L, freeDelta = 1_000_00L, reserveDelta = -1_000_00L, savingsJarId = 1L
            )
        )
        val plan = SavingsEngine.plan(
            jar = jar(target = 100_000_00L, balance = 35_000_00L, monthly = 10_000_00L, targetDate = today.plusMonths(6)),
            goals = goals(10_000_00L, 40_000_00L, 30_000_00L, 20_000_00L),
            operations = operations,
            today = today
        )
        assertEquals(4_000_00L, plan.depositedThisMonth)
        assertEquals(6_000_00L, plan.monthlyRemaining)
        assertEquals(65_000_00L, plan.remaining)
        assertEquals(7, plan.forecastMonths)
        assertEquals(today.plusMonths(7), plan.forecastDate)
        // 65 000 / 6 months = 10 833.33 ₽ -> 10 833.34 ₽/мес to be safe.
        assertEquals(10_833_34L, plan.requiredMonthly)
        assertEquals(false, plan.onTrack)
        assertFalse(plan.goalDatePassed)
        assertFalse(plan.reached)
    }

    @Test
    fun `no monthly amount means no forecast, reached goal hides remaining`() {
        val today = LocalDate.of(2027, 1, 15)
        var plan = SavingsEngine.plan(
            jar = jar(target = 10_000_00L, balance = 2_000_00L, monthly = 0L),
            goals = goals(2_000_00L, 8_000_00L),
            operations = emptyList(),
            today = today
        )
        assertNull(plan.forecastMonths)
        assertNull(plan.forecastDate)
        assertNull(plan.requiredMonthly)

        plan = SavingsEngine.plan(
            jar = jar(target = 10_000_00L, balance = 10_000_00L, monthly = 5_000_00L, targetDate = today.minusDays(1)),
            goals = goals(2_000_00L, 8_000_00L),
            operations = emptyList(),
            today = today
        )
        assertTrue(plan.reached)
        assertEquals(0L, plan.remaining)
        assertNull(plan.forecastMonths)
        assertNull(plan.requiredMonthly)
        assertNull(plan.requiredMonthly)
        assertFalse(plan.goalDatePassed) // goal already reached — date no longer matters
    }

    @Test
    fun `passed target date is reported while money is still missing`() {
        val today = LocalDate.of(2027, 1, 15)
        val plan = SavingsEngine.plan(
            jar = jar(target = 10_000_00L, balance = 2_000_00L, monthly = 5_000_00L, targetDate = today.minusDays(1)),
            goals = goals(2_000_00L, 8_000_00L),
            operations = emptyList(),
            today = today
        )
        assertTrue(plan.goalDatePassed)
        assertNotNull(plan.requiredMonthly)
        assertFalse(plan.reached)
    }
}
