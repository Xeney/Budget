package com.damir.budget.ui

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.damir.budget.data.OpKind
import com.damir.budget.data.SavingsGoalDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiJarFlowTest : UiTestBase() {
    @Test
    fun createJarWithGoalsDepositSpendAndReturnThroughUi() {
        waitText("Свободно сейчас")
        runBlocking { repo.addIncome(today.minusDays(1), 100_000_00L, 13, "Стартовые деньги") }
        clickText("Планы")
        waitText("Фонды")
        clickText("Копилка")
        waitText("Копилка с целями")
        clickText("Создать копилку")
        waitText("Новая копилка")

        setField(0, "Большой отпуск")
        setField(1, "Поездка летом")
        setField(2, "100000")
        setField(3, "10000")
        listOf("Квартира", "Билеты", "Еда", "Развлечения").forEach { goalName ->
            composeRule.onNodeWithTag("jar_add_goal").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        setField(4, "Квартира")
        setField(5, "10000")
        setField(6, "Билеты")
        setField(7, "40000")
        setField(8, "Еда")
        setField(9, "30000")
        setField(10, "Развлечения")
        setField(11, "20000")
        waitText("Распределено по целям", substring = true)
        composeRule.onNodeWithTag("jar_form_save").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.savingsJars.first().isNotEmpty() } }
        waitGone("Новая копилка")

        val jar = runBlocking { repo.savingsJars.first().single() }
        assertEquals("Большой отпуск", jar.name)
        assertEquals(100_000_00L, jar.targetAmount)
        assertEquals(10_000_00L, jar.monthlyAmount)
        val goals = runBlocking { repo.savingsGoals.first().filter { it.jarId == jar.id }.sortedBy { it.orderIndex } }
        assertEquals(listOf("Квартира", "Билеты", "Еда", "Развлечения"), goals.map { it.name })
        assertEquals(listOf(10_000_00L, 40_000_00L, 30_000_00L, 20_000_00L), goals.map { it.amount })
        waitText("Большой отпуск")
        snapshot("plans-jar-list.png")

        // Open the jar and deposit 25 000 ₽: 25% progress, proportional goals.
        clickText("Большой отпуск")
        waitText("План накоплений")
        snapshot("jar-detail-top.png")
        clickText("Отложить")
        waitText("Отложить в копилку")
        setField(0, "25000")
        composeRule.onNodeWithTag("jar_deposit_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.savingsJars.first().first { it.id == jar.id }.balance == 25_000_00L } }
        waitGone("Отложить в копилку")
        assertEquals(75_000_00L, freeBalance())
        assertTrue(runBlocking { repo.operations.first().any { it.kind == OpKind.SAVINGS_IN && it.amount == 25_000_00L } })

        scrollToText("Накоплено 2\u00A0500", substring = true)
        waitText("Накоплено 2\u00A0500\u00A0₽ из 10\u00A0000\u00A0₽", substring = true)
        waitText("Накоплено 10\u00A0000\u00A0₽ из 40\u00A0000\u00A0₽", substring = true)
        waitText("Накоплено 7\u00A0500\u00A0₽ из 30\u00A0000\u00A0₽", substring = true)
        waitText("Накоплено 5\u00A0000\u00A0₽ из 20\u00A0000\u00A0₽", substring = true)
        snapshot("jar-detail-goals.png")

        // Spend 4 000 ₽ from the jar: the balance drops, free money does not change.
        clickTextScrolled("Потратить")
        waitText("Потратить из копилки")
        setField(0, "4000")
        composeRule.onNodeWithTag("jar_spend_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.savingsJars.first().first { it.id == jar.id }.balance == 21_000_00L } }
        waitGone("Потратить из копилки")
        assertEquals(75_000_00L, freeBalance())
        val spend = runBlocking { repo.operations.first().first { it.kind == OpKind.SAVINGS_PAYOUT } }
        assertEquals(4_000_00L, spend.expenseAmount)
        assertEquals(10L, spend.categoryId)
        assertEquals(0L, spend.freeDelta)

        // Return 1 000 ₽ to free money.
        clickTextScrolled("Вернуть")
        waitText("Вернуть из копилки")
        setField(0, "1000")
        composeRule.onNodeWithTag("jar_withdraw_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.savingsJars.first().first { it.id == jar.id }.balance == 20_000_00L } }
        waitGone("Вернуть из копилки")
        assertEquals(76_000_00L, freeBalance())
        assertTrue(runBlocking { repo.operations.first().any { it.kind == OpKind.SAVINGS_OUT && it.amount == 1_000_00L } })
    }
}
