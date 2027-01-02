package com.damir.budget.ui

import com.damir.budget.data.PayoutDraft
import com.damir.budget.data.SavingsGoalDraft
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.Recurrence
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiSettingsExportTest : UiTestBase() {
    @Test
    fun historyForAiSheetShowsPeriodAndPreviewCounts() {
        waitText("Свободно сейчас")
        runBlocking {
            repo.addIncome(today.minusDays(1), 100_000_00L, 13, "Зарплата")
            repo.addExpense(today, 2_000_00L, 1, "Обед")
            repo.createFund(
                "Обучение", "", listOf(
                    PayoutDraft(
                        title = "Взнос", amount = 10_000_00L,
                        firstDueDate = LocalDate.of(2027, 3, 1),
                        recurrence = Recurrence.YEARLY, categoryId = 6
                    )
                )
            )
            repo.createSavingsJar(
                "Отпуск", "", 100_000_00L, 10_000_00L, null,
                listOf(SavingsGoalDraft("Билеты", 100_000_00L))
            )
            repo.createCredit(
                "Кредит", 50_000_00L, 0L, 5_000_00L, 0L, today.plusDays(5)
            )
            repo.createPersonDebt(
                "Мама", DebtDirection.OWED_BY_ME, "", 10_000_00L, 0L, PersonDebtMode.ANNUITY,
                today, today.plusMonths(1), today.plusMonths(5)
            )
        }
        clickDescription("Настройки")
        waitText("Настройки")
        scrollToText("Выгрузить историю для ИИ", substring = true)
        snapshot("settings-data.png")
        clickText("Выгрузить историю для ИИ (Markdown)")
        waitText("История для ИИ")
        waitText("Что попадёт в документ")
        waitText("Операции за период: 2 шт.", substring = true)
        waitText("Фонды: 1", substring = true)
        waitText("Копилки: 1", substring = true)
        waitText("Кредиты: 1", substring = true)
        waitText("Долги людям: 1", substring = true)
        waitText("Выгрузить историю")
        snapshot("settings-ai-export.png")
        clickDescription("Закрыть")
        waitGone("Что попадёт в документ")
    }
}
