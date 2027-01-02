package com.damir.budget.ui

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.damir.budget.BudgetApp
import com.damir.budget.data.DEFAULT_DAILY_EXPENSE_KINDS
import com.damir.budget.data.OpKind
import com.damir.budget.domain.Dates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiDailySumsFlowTest : UiTestBase() {
    @Test
    fun dailyTotalsRespectFiltersAndInScreenSumFilter() {
        waitText("Свободно сейчас")
        val day1 = today
        val day0 = today.minusDays(1)
        val day2 = today.minusDays(2)
        runBlocking {
            repo.addIncome(day1, 50_000_00L, 13, "Подработка")
            repo.addExpense(day1, 2_000_00L, 1, "Продукты")
            repo.addIncome(day0, 10_000_00L, 13, "Небольшой доход")
            repo.addExpense(day2, 1_500_00L, 3, "Транспорт")
        }
        clickText("Операции")
        waitText("Настроить суммы за день")
        waitText("Подработка")

        composeRule.onNodeWithTag("day_expense_$day1").assertTextEquals("−2\u00A0000\u00A0₽")
        composeRule.onNodeWithTag("day_income_$day1").assertTextEquals("+50\u00A0000\u00A0₽")
        composeRule.onNodeWithTag("day_expense_$day0").assertTextEquals("0 ₽")
        composeRule.onNodeWithTag("day_income_$day0").assertTextEquals("+10\u00A0000\u00A0₽")
        composeRule.onNodeWithTag("day_expense_$day2").assertTextEquals("−1\u00A0500\u00A0₽")
        assertEquals(0, composeRule.onAllNodesWithTag("day_income_$day2").fetchSemanticsNodes().size)
        snapshot("operations-daily-sums.png")

        // Only expenses: the income-only day disappears, zero is still shown for days without expenses.
        clickText("Расходы")
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("day_expense_$day1").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Небольшой доход").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(0, composeRule.onAllNodesWithTag("day_expense_$day0").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("day_income_$day1").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("day_expense_$day2").assertTextEquals("−1\u00A0500\u00A0₽")

        // Only income: only the income filter value is displayed on income days.
        clickText("Доходы")
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("day_income_$day0").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Транспорт").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("day_income_$day0").assertTextEquals("+10\u00A0000\u00A0₽")
        composeRule.onNodeWithTag("day_income_$day1").assertTextEquals("+50\u00A0000\u00A0₽")
        assertEquals(0, composeRule.onAllNodesWithTag("day_expense_$day1").fetchSemanticsNodes().size)

        // Transfers: neutral operation count (no red/green sums).
        clickText("Переводы")
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithText("В этом фильтре пусто").fetchSemanticsNodes().isNotEmpty()
        }

        // Back to all and open the in-screen filter of daily sums.
        clickText("Все")
        waitText("Настроить суммы за день")
        composeRule.onNodeWithTag("daily_sum_filter").performClick()
        composeRule.waitForIdle()
        waitText("Суммы за день")
        waitText("Обычные расходы")
        snapshot("daily-sums-filter.png")

        // Disable regular expenses: the daily expense total becomes 0 ₽.
        composeRule.onNodeWithTag("daily_kind_${OpKind.EXPENSE.name}").performScrollTo().performClick()
        composeRule.waitForIdle()
        val settingsRepo = (composeRule.activity.application as BudgetApp).settingsRepository
        composeRule.waitUntil(8_000) {
            runBlocking { OpKind.EXPENSE !in settingsRepo.settings.first().dailyExpenseKinds }
        }
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Суммы за день")
        waitText("Суммы за день · изменено")
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag("day_expense_$day1").assertTextEquals("0 ₽")
            }.isSuccess
        }
        composeRule.onNodeWithTag("day_income_$day1").assertTextEquals("+50\u00A0000\u00A0₽")
        snapshot("operations-daily-sums-customized.png")

        // Reset to defaults brings regular expenses back.
        composeRule.onNodeWithTag("daily_sum_filter").performClick()
        composeRule.waitForIdle()
        waitText("Суммы за день")
        composeRule.onNodeWithTag("daily_filter_reset").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(8_000) {
            runBlocking {
                val s = settingsRepo.settings.first()
                s.dailyExpenseKinds == DEFAULT_DAILY_EXPENSE_KINDS && !s.dailySumsCustomized
            }
        }
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Суммы за день")
        waitText("Настроить суммы за день")
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag("day_expense_$day1").assertTextEquals("−2\u00A0000\u00A0₽")
            }.isSuccess
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiReportsFlowTest : UiTestBase() {
    @Test
    fun donutChartBarDrilldownAndOperationsListWithComments() {
        waitText("Свободно сейчас")
        runBlocking {
            repo.addIncome(today, 50_000_00L, 13, "Подработка на выходных")
            repo.addExpense(today, 10_000_00L, 1, "Большая закупка")
            repo.addExpense(today, 5_000_00L, 9, "Кино с друзьями")
        }
        clickText("Итоги")
        waitText("Главное")
        waitText("Куда ушли деньги")

        // Donut under the dynamics with a toggle and a legend.
        scrollToText("Структура")
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithContentDescription("Круговая диаграмма: Расходы", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        snapshot("reports-donut.png")

        // Tapping a legend category opens its operations with comments.
        composeRule.onNodeWithTag("donut_legend_Продукты").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitText("Операции: Продукты")
        waitText("Расходы: 10\u00A0000\u00A0₽ · ", substring = true)
        waitText("Большая закупка")
        snapshot("reports-category-operations.png")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Операции: Продукты")

        // Tapping the day bar opens all operations of that day.
        scrollToText("Динамика по дням")
        composeRule.onNodeWithTag("report_bar_${today.dayOfMonth - 1}").performClick()
        composeRule.waitForIdle()
        waitText("Операции за ${Dates.format(today)}")
        waitText("Кино с друзьями")
        waitText("Подработка на выходных")
        snapshot("reports-day-operations.png")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Операции за ${Dates.format(today)}")

        // Inline operations list at the bottom shows comments and detail sheet.
        scrollToText("Операции за период")
        scrollToText("Подработка на выходных", substring = true)
        waitText("Большая закупка")
        waitText("Кино с друзьями")
        waitText("Подработка на выходных")
        snapshot("reports-operations-list.png")
        clickTextScrolled("Кино с друзьями")
        waitText("Комментарий")
        waitText("Развлечения")
        snapshot("report-operation-detail.png")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Комментарий")
    }
}
