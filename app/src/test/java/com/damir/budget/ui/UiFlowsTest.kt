package com.damir.budget.ui

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.lifecycle.ViewModelProvider
import com.damir.budget.BudgetApp
import com.damir.budget.data.AccentColor
import com.damir.budget.data.OpKind
import com.damir.budget.data.PayoutDraft
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.Recurrence
import com.damir.budget.domain.ReportEngine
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
class UiExpenseFlowTest : UiTestBase() {
    @Test
    fun addEditDeleteExpenseThroughOperationsUi() {
        waitText("Свободно сейчас")
        clickText("Операции")
        waitText("Пока нет операций")
        clickDescription("Добавить операцию")
        waitText("Новый расход")
        waitText("Продукты") // categories are loaded, the default category is selected

        setField(0, "1500")
        setField(1, "обед")
        composeRule.onNodeWithTag("operation_save").performScrollTo().performClick()
        composeRule.waitForIdle()

        waitDb { runBlocking { repo.operations.first().any { it.expenseAmount == 150_000L } } }
        waitGone("Новый расход")
        waitText("Продукты")
        assertEquals(-150_000L, freeBalance())

        // Edit
        clickText("Продукты")
        waitText("Изменить операцию")
        assertEquals("1500", fieldText(0))
        setField(0, "2000")
        composeRule.onNodeWithTag("operation_save").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.operations.first().singleOrNull()?.amount == 200_000L } }
        waitGone("Изменить операцию")
        assertEquals(-200_000L, freeBalance())

        // Delete
        clickText("Продукты")
        waitText("Изменить операцию")
        clickTextScrolled("Удалить операцию")
        waitText("Удалить операцию?")
        clickText("Удалить")
        waitDb { runBlocking { repo.operations.first().isEmpty() } }
        assertEquals(0L, freeBalance())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiCreditFormFlowTest : UiTestBase() {
    @Test
    fun createCreditThroughFormAutoCalculatesMandatoryAndPreview() {
        waitText("Свободно сейчас")
        clickText("Планы")
        waitText("Фонды")
        clickText("Кредиты")
        clickDescription("Добавить кредит")
        waitText("Новый кредит")

        setField(0, "Тестовый кредит")
        setField(1, "100000")
        setField(2, "12")
        // Default term is 3 years 0 months; mandatory payment is filled automatically.
        composeRule.waitUntil(8_000) { fieldText(5) == "3321,43" }
        assertEquals("3", fieldText(3))
        assertEquals("0", fieldText(4))
        setField(6, "1000")
        waitText("Закрытие по плану")
        composeRule.onNodeWithTag("credit_form_save").performScrollTo().performClick()
        composeRule.waitForIdle()

        waitDb { runBlocking { repo.credits.first().isNotEmpty() } }
        waitGone("Новый кредит")
        val credit = runBlocking { repo.credits.first().single() }
        assertEquals("Тестовый кредит", credit.name)
        assertEquals(10_000_000L, credit.balance)
        assertEquals(1200L, credit.annualRateBp)
        assertEquals(332_143L, credit.mandatoryPayment)
        assertEquals(100_000L, credit.plannedExtra)
        assertEquals(today.plusMonths(1), credit.anchorDate)
        assertTrue(credit.targetPeriods in 12..35)
        waitText("Тестовый кредит")
        waitText("Закрытие по плану")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiPersonDebtFormFlowTest : UiTestBase() {
    @Test
    fun createPersonDebtThroughFormShowsSchedulePreview() {
        waitText("Свободно сейчас")
        clickText("Планы")
        waitText("Людям")
        clickText("Людям")
        waitText("Долги людям")
        clickDescription("Добавить долг")
        waitText("Новый долг человеку")

        setField(0, "Пётр")
        setField(1, "10000")
        setField(2, "0")
        setField(3, "наличными 5-го числа")
        // 10 000 ₽ равными платежами на 12 месяцев без процентов = 833,33 ₽/мес
        waitText("833,33", substring = true)
        composeRule.onNodeWithTag("person_debt_form_save").performScrollTo().performClick()
        composeRule.waitForIdle()

        waitDb { runBlocking { repo.personDebts.first().isNotEmpty() } }
        waitGone("Новый долг человеку")
        val debt = runBlocking { repo.personDebts.first().single() }
        assertEquals("Пётр", debt.personName)
        assertEquals(DebtDirection.OWED_BY_ME, debt.direction)
        assertEquals(PersonDebtMode.ANNUITY, debt.mode)
        assertEquals(1_000_000L, debt.principalBalance)
        assertEquals(0L, debt.annualRateBp)
        assertEquals(today.plusMonths(12), debt.endDate)
        assertEquals("наличными 5-го числа", debt.note)
        waitText("Пётр")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiSalaryYesFlowTest : UiTestBase() {
    @Test
    fun salaryPromptConfirmsExactAmountOnlyAfterUserAgrees() {
        runBlocking { repo.saveSalarySchedule(150_000_00L, 1, true) }
        waitText("Пришла зарплата?")
        assertTrue(runBlocking { repo.operations.first().isEmpty() })
        clickText("Да, пришла")
        waitDb { runBlocking { repo.operations.first().any { it.salaryMonthKey != null } } }
        val op = runBlocking { repo.operations.first().single() }
        assertEquals(OpKind.INCOME, op.kind)
        assertEquals(15_000_000L, op.amount)
        assertEquals(15_000_000L, freeBalance())
        waitGone("Пришла зарплата?")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiSalaryOtherFlowTest : UiTestBase() {
    @Test
    fun salaryPromptAllowsDifferentAmount() {
        runBlocking { repo.saveSalarySchedule(150_000_00L, 1, true) }
        waitText("Пришла зарплата?")
        clickText("Другая сумма")
        waitText("Зарплата за этот месяц")
        setField(0, "140000")
        clickTextScrolled("Записать доход")
        waitDb { runBlocking { repo.operations.first().any { it.salaryMonthKey != null } } }
        val op = runBlocking { repo.operations.first().single() }
        assertEquals(14_000_000L, op.amount)
        assertTrue(op.note.contains("вручную"))
        assertEquals(14_000_000L, freeBalance())
        waitGone("Пришла зарплата?")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiPlanAllocationFlowTest : UiTestBase() {
    @Test
    fun allocatePlanReservesFundAndCreditAtomically() {
        val fundId: Long
        val creditId: Long
        runBlocking {
            repo.addIncome(today.minusDays(2), 100_000_00L, 13)
            fundId = repo.createFund(
                "Цель", "", listOf(
                    PayoutDraft(
                        title = "Выплата", amount = 50_000_00L, firstDueDate = today.plusDays(10),
                        recurrence = Recurrence.NONE, categoryId = 10
                    )
                )
            )
            repo.reserveToFund(fundId, 10_000_00L, today.minusDays(1))
            // Keep the due date inside the current calendar month on any day of the month.
            val dueSoon = if (today.dayOfMonth <= 20) today.plusDays(2) else today
            creditId = repo.createCredit(
                name = "Ноль", balance = 100_000_00L, annualRateBp = 0L,
                mandatoryPayment = 10_000_00L, plannedExtra = 0L, nextDueDate = dueSoon
            )
            repo.reserveToCredit(creditId, 5_000_00L, today.minusDays(1))
        }
        waitText("Свободно сейчас")
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithText("85\u00A0000\u00A0₽", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        scrollToText("Разложить по плану")
        clickText("Разложить по плану", substring = true)
        waitText("Отложить ", substring = true)
        composeRule.onNodeWithTag("plan_allocate_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()

        waitDb { runBlocking { repo.funds.first().first { it.id == fundId }.balance == 50_000_00L } }
        assertEquals(50_000_00L, runBlocking { repo.funds.first().first { it.id == fundId }.balance })
        assertEquals(10_000_00L, runBlocking { repo.credits.first().first { it.id == creditId }.reserved })
        assertEquals(40_000_00L, freeBalance())
        val ops = runBlocking { repo.operations.first() }
        assertEquals(2, ops.count { it.kind == OpKind.RESERVE_IN && it.note == "По плану на месяц" })
        val report = ReportEngine.buildReport(ops, runBlocking { repo.categories.first() }, today, today)
        assertEquals(0L, report.totals.income)
        assertEquals(0L, report.totals.expense)
        assertEquals(45_000_00L, report.totals.reserveIn)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiFundFlowTest : UiTestBase() {
    @Test
    fun createFundWithTwoPayoutsReserveAndPayThroughUi() {
        waitText("Свободно сейчас")
        runBlocking { repo.addIncome(today.minusDays(1), 200_000_00L, 13) }
        clickText("Планы")
        waitText("Фонды и цели")
        clickDescription("Добавить фонд")
        waitText("Новый фонд")

        setField(0, "Обучение")
        setField(1, "вуз")
        clickTextScrolled("Добавить выплату")
        waitText("Выплата 1")
        setField(2, "Январь")
        setField(3, "70000")
        clickTextScrolled("Добавить выплату")
        waitText("Выплата 2")
        setField(4, "Август")
        setField(5, "70000")
        composeRule.onNodeWithTag("fund_form_save").performScrollTo().performClick()
        composeRule.waitForIdle()

        waitDb { runBlocking { repo.funds.first().isNotEmpty() } }
        waitGone("Новый фонд")
        val fund = runBlocking { repo.funds.first().single() }
        assertEquals("Обучение", fund.name)
        val rules = runBlocking { repo.payoutRules.first().filter { it.fundId == fund.id }.sortedBy { it.id } }
        assertEquals(2, rules.size)
        assertEquals(listOf("Январь", "Август"), rules.map { it.title })
        assertTrue(rules.all { it.amount == 7_000_000L && it.recurrence == Recurrence.YEARLY && it.categoryId == 6L })
        waitText("Обучение")
        clickText("Обучение")
        waitText("План выплат")

        // Reserve 20 000 ₽ into the fund
        clickText("Отложить")
        waitText("Отложить в фонд")
        setField(0, "20000")
        composeRule.onNodeWithTag("amount_sheet_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.funds.first().first { it.id == fund.id }.balance == 2_000_000L } }
        waitGone("Отложить в фонд")
        assertEquals(180_000_00L, freeBalance())

        // Pay 70 000 ₽ from the fund: 20 000 from reserve, 50 000 from free money
        clickText("Выплатить")
        waitText("Выплата из фонда")
        composeRule.onNodeWithTag("fund_payout_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.operations.first().any { it.kind == OpKind.FUND_PAYOUT } } }
        waitGone("Выплата из фонда")
        assertEquals(0L, runBlocking { repo.funds.first().first { it.id == fund.id }.balance })
        assertEquals(130_000_00L, freeBalance())
        val payout = runBlocking { repo.operations.first().first { it.kind == OpKind.FUND_PAYOUT } }
        assertEquals(7_000_000L, payout.expenseAmount)
        assertEquals(-2_000_000L, payout.reserveDelta)
        assertEquals(-5_000_000L, payout.freeDelta)
        assertEquals(6L, payout.categoryId)
        waitText("Выплата: Январь", substring = true)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiCreditActionsFlowTest : UiTestBase() {
    @Test
    fun cancelLastPaymentAndChangeExtraThroughCreditDetail() {
        val creditId: Long
        runBlocking {
            repo.addIncome(today.minusDays(2), 200_000_00L, 13)
            creditId = repo.createCredit(
                name = "Досрочный", balance = 120_000_00L, annualRateBp = 0L,
                mandatoryPayment = 10_000_00L, plannedExtra = 5_000_00L, nextDueDate = today.plusDays(1)
            )
            repo.payCredit(creditId, 0L, today) // skip early via repository to prepare history
        }
        waitText("Свободно сейчас")
        clickText("Планы")
        clickText("Кредиты")
        waitText("Досрочный")
        clickText("Досрочный")
        waitText("График платежей")

        // Cancel the last payment from the history
        scrollToText("Отменить последний платёж")
        clickText("Отменить последний платёж")
        waitText("Отменить последний платёж?")
        clickText("Отменить платёж")
        waitDb { runBlocking { repo.creditPayments.first().none { it.creditId == creditId } } }
        val restored = runBlocking { repo.credits.first().first { it.id == creditId } }
        assertEquals(120_000_00L, restored.balance)
        assertEquals(5_000_00L, restored.plannedExtra)
        assertEquals(0, restored.paidPeriods)

        // Change the planned extra to 10 000 ₽: 120 000 / (10 000 + 10 000) = 6 months
        scrollToText("Остаток основного долга")
        clickText("Изменить взнос")
        waitText("Досрочный платёж в месяц")
        assertEquals("5000", fieldText(0))
        setField(0, "10000")
        composeRule.onNodeWithTag("amount_sheet_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.credits.first().first { it.id == creditId }.plannedExtra == 1_000_000L } }
        waitGone("Досрочный платёж в месяц")
        val changed = runBlocking { repo.credits.first().first { it.id == creditId } }
        assertEquals(6, changed.targetPeriods)
        assertEquals(today.plusDays(1).plusMonths(5), changed.toPlanState().plannedPayoffDate)
        waitText("10\u00A0000\u00A0₽/мес", substring = true)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiPersonDebtPayFlowTest : UiTestBase() {
    @Test
    fun partialPaymentUsesReserveAndRecalculatesScheduleThenCancel() {
        val debtId: Long
        runBlocking {
            repo.addIncome(today.minusDays(2), 100_000_00L, 13)
            debtId = repo.createPersonDebt(
                personName = "Виктор", direction = DebtDirection.OWED_BY_ME, note = "",
                principal = 30_000_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
                startDate = today.minusMonths(1), nextPaymentDate = today, endDate = today.plusMonths(9)
            )
            repo.reserveToPersonDebt(debtId, 3_000_00L, today.minusDays(1))
        }
        waitText("Свободно сейчас")
        clickText("Планы")
        clickText("Людям")
        waitText("Виктор")
        clickText("Виктор")
        waitText("Как платить")
        clickText("Оплатить ", substring = true)
        waitText("Платёж по долгу")

        // Pay only 1 500 ₽ instead of 3 000 ₽: the next payments rise to 28 500 / 9 = 3 166,67 ₽
        setField(0, "1500")
        waitText("166,67", substring = true)
        composeRule.onNodeWithTag("person_debt_pay_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { repo.personDebtPayments.first().isNotEmpty() } }
        waitGone("Платёж по долгу")
        val paidDebt = runBlocking { repo.personDebts.first().first { it.id == debtId } }
        assertEquals(2_850_000L, paidDebt.principalBalance)
        assertEquals(1_500_00L, paidDebt.reserved)
        assertEquals(97_000_00L, freeBalance())
        val op = runBlocking { repo.operations.first().first { it.personDebtPaymentId != null } }
        assertEquals(OpKind.PERSON_DEBT_PAYMENT, op.kind)
        assertEquals(150_000L, op.expenseAmount)
        assertEquals(-150_000L, op.reserveDelta)
        assertEquals(0L, op.freeDelta)

        // Cancel the payment: debt, reserve and free balance return to the previous state.
        scrollToText("Отменить последний платёж")
        clickText("Отменить последний платёж")
        waitText("Отменить последний платёж?")
        clickText("Отменить платёж")
        waitDb { runBlocking { repo.personDebtPayments.first().isEmpty() } }
        val restored = runBlocking { repo.personDebts.first().first { it.id == debtId } }
        assertEquals(3_000_000L, restored.principalBalance)
        assertEquals(3_000_00L, restored.reserved)
        assertEquals(today, restored.nextPaymentDate)
        assertEquals(97_000_00L, freeBalance())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiSettingsFlowTest : UiTestBase() {
    @Test
    fun saveSalarySettingsAndSwitchToDarkTheme() {
        val app = composeRule.activity.application as BudgetApp
        waitText("Свободно сейчас")
        runBlocking {
            repo.addIncome(today.minusDays(3), 120_000_00L, 13)
            repo.addExpense(today.minusDays(2), 40_000_00L, 1, "продукты")
            repo.saveSalarySchedule(100_000_00L, 1, true)
        }
        waitText("Пришла зарплата?")
        clickDescription("Настройки")
        waitText("Настройки")

        // Fields: expected salary, day of month. Day 1 is already due on any day of the month.
        setField(0, "160000")
        setField(1, "1")
        clickTextScrolled("Сохранить настройки зарплаты")
        waitDb {
            runBlocking {
                app.database.dao().getSalarySchedule()?.let { it.expectedAmount == 16_000_000L && it.dayOfMonth == 1 && it.enabled } == true
            }
        }
        waitText("Вопрос уже ждёт", substring = true)

        scrollToText("Тёмная")
        clickText("Тёмная")
        waitDb { runBlocking { app.settingsRepository.settings.first().themeMode == com.damir.budget.data.ThemeMode.DARK } }
        snapshot("dark-settings.png")

        // Wait until the "salary saved" snackbar disappears so it does not cover the swatches.
        waitGone("Настройки зарплаты сохранены", timeout = 10_000)

        // Accent color picker
        scrollToText("Выбран: Зелёный")
        composeRule.onNodeWithContentDescription("Цвет акцента: Синий").performClick()
        composeRule.waitForIdle()
        waitDb { runBlocking { app.settingsRepository.settings.first().accentColor == AccentColor.BLUE } }
        waitText("Выбран: Синий")
        snapshot("dark-settings-blue.png")

        // Update button is available in the About section
        scrollToText("Проверить обновления")
        waitText("Проверить обновления")
        waitText("версия 1.2.0", substring = true)
        snapshot("settings-update-button.png")

        clickBackArrow()
        waitText("Свободно сейчас")
        waitText("Пришла зарплата?")
        snapshot("dark-overview.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiPlansSwipeFlowTest : UiTestBase() {
    @Test
    fun swipeBetweenPlanTabsAndSyncWithSegmentedTabs() {
        waitText("Свободно сейчас")
        runBlocking {
            repo.createFund("Свайп-фонд", "", emptyList())
            repo.createSavingsJar(
                "Свайп-копилка", "", 50_000_00L, 5_000_00L, null,
                listOf(com.damir.budget.data.SavingsGoalDraft("Цель", 25_000_00L))
            )
            repo.createCredit(
                name = "Свайп-кредит", balance = 100_000_00L, annualRateBp = 0L,
                mandatoryPayment = 10_000_00L, plannedExtra = 0L, nextDueDate = today.plusDays(5)
            )
            repo.createPersonDebt(
                personName = "Свайп-долг", direction = DebtDirection.OWED_BY_ME, note = "",
                principal = 10_000_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
                startDate = today, nextPaymentDate = today.plusMonths(1), endDate = today.plusMonths(10)
            )
        }
        val vm = ViewModelProvider(composeRule.activity)[BudgetViewModel::class.java]
        clickText("Планы")
        waitText("Свайп-фонд")
        waitDb { vm.plansTab.value == 0 }

        composeRule.onNodeWithTag("plans_pager").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        waitDb { vm.plansTab.value == 1 }
        waitText("Свайп-копилка")
        snapshot("plans-swipe-jar.png")

        composeRule.onNodeWithTag("plans_pager").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        waitDb { vm.plansTab.value == 2 }
        waitText("Свайп-кредит")
        snapshot("plans-swipe-credit.png")

        composeRule.onNodeWithTag("plans_pager").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        waitDb { vm.plansTab.value == 3 }
        waitText("Свайп-долг")
        snapshot("plans-swipe-person.png")

        composeRule.onNodeWithTag("plans_pager").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        waitDb { vm.plansTab.value == 2 }

        clickText("Фонды")
        composeRule.waitForIdle()
        waitDb { vm.plansTab.value == 0 }
        waitText("Свайп-фонд")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiUnsavedChangesFlowTest : UiTestBase() {
    @Test
    fun closingSheetWithTypedDataAsksForConfirmation() {
        waitText("Свободно сейчас")

        // A clean sheet closes without questions.
        clickText("Расход")
        waitText("Новый расход")
        waitText("Продукты")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Новый расход")
        assertTrue(runBlocking { repo.operations.first().isEmpty() })

        // Typed data triggers the discard confirmation.
        clickText("Расход")
        waitText("Новый расход")
        waitText("Продукты")
        setField(0, "1500")
        setField(1, "обед")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitText("Закрыть без сохранения?")
        snapshot("unsaved-changes-dialog.png")

        // "Do not close" keeps the sheet and the entered data.
        clickText("Не закрывать")
        composeRule.waitForIdle()
        waitGone("Закрыть без сохранения?")
        waitText("Новый расход")
        assertEquals("1500", fieldText(0))
        assertEquals("обед", fieldText(1))

        // Second attempt: confirm discarding, nothing is saved.
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitText("Закрыть без сохранения?")
        clickText("Закрыть без сохранения")
        composeRule.waitForIdle()
        waitGone("Новый расход")
        waitGone("Закрыть без сохранения?")
        assertTrue(runBlocking { repo.operations.first().isEmpty() })
    }
}
