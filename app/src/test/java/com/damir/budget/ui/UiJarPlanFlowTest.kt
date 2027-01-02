package com.damir.budget.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.damir.budget.data.OpKind
import com.damir.budget.data.SavingsGoalDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiJarPlanFlowTest : UiTestBase() {
    @Test
    fun jarWithMonthlyContributionAppearsInOverviewPlanAndAllocates() {
        waitText("Свободно сейчас")
        runBlocking {
            repo.addIncome(today.minusDays(1), 100_000_00L, 13)
            repo.createSavingsJar(
                "Плановая", "на отпуск", 100_000_00L, 10_000_00L, null,
                listOf(SavingsGoalDraft("Билеты", 40_000_00L), SavingsGoalDraft("Отель", 60_000_00L))
            )
        }
        waitText("Свободно сейчас")
        scrollToText("Разложить по плану")
        waitText("Копилка «Плановая»")
        clickText("Разложить по плану", substring = true)
        waitText("Разложить по плану")
        waitText("Копилка «Плановая»")
        composeRule.onNodeWithTag("plan_allocate_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()

        waitDb { runBlocking { repo.savingsJars.first().first { it.name == "Плановая" }.balance == 10_000_00L } }
        assertEquals(90_000_00L, freeBalance())
        val planOp = runBlocking { repo.operations.first().first { it.kind == OpKind.SAVINGS_IN && it.note == "По плану на месяц" } }
        assertEquals(10_000_00L, planOp.amount)
        val jarId = runBlocking { repo.savingsJars.first().first { it.name == "Плановая" }.id }
        assertEquals(jarId, planOp.savingsJarId)
    }
}
