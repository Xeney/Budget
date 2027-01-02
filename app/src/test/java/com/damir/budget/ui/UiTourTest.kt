package com.damir.budget.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.damir.budget.BudgetApp
import com.damir.budget.MainActivity
import com.damir.budget.data.PayoutDraft
import com.damir.budget.data.SavingsGoalDraft
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.Money
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.Recurrence
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiTourTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val shotDir = File("C:/Windows/Temp/opencode/ui-shots").apply { mkdirs() }
    private val today: LocalDate = LocalDate.now()

    private fun snapshot(name: String) {
        composeRule.waitForIdle()
        val activity = composeRule.activity
        composeRule.runOnUiThread {
            val base = activity.window.decorView
            if (base.width == 0 || base.height == 0) return@runOnUiThread
            val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val wmgClass = Class.forName("android.view.WindowManagerGlobal")
            val wmg = wmgClass.getMethod("getInstance").invoke(null)
            @Suppress("UNCHECKED_CAST")
            val windows = wmgClass.getMethod("getWindowViews").invoke(wmg) as List<View>
            val ordered = if (windows.contains(base)) windows.sortedBy { if (it === base) 0 else 1 } else listOf(base) + windows
            ordered.forEach { view ->
                if (view.visibility == View.VISIBLE && view.width > 0 && view.height > 0) {
                    println("UI-WINDOW $name ${view.javaClass.simpleName} ${view.width}x${view.height} pos=${view.left},${view.top}")
                    view.draw(canvas)
                }
            }
            FileOutputStream(File(shotDir, name)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            println("UI-SHOT $name ${bitmap.width}x${bitmap.height}")
        }
    }

    private fun waitText(text: String, substring: Boolean = false, timeout: Long = 12_000) {
        composeRule.waitUntil(timeout) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitGone(text: String, timeout: Long = 12_000) {
        composeRule.waitUntil(timeout) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun clickText(text: String, substring: Boolean = false) {
        waitText(text, substring)
        composeRule.onAllNodesWithText(text, substring = substring)[0].performClick()
        composeRule.waitForIdle()
    }

    private fun clickTextScrolled(text: String, substring: Boolean = false) {
        waitText(text, substring)
        composeRule.onAllNodesWithText(text, substring = substring)[0].performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun scrollToText(text: String, substring: Boolean = true) {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(text, substring = substring))
        composeRule.waitForIdle()
    }

    private fun swipeListUp() {
        composeRule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }
        composeRule.waitForIdle()
    }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun clickBackArrow() {
        composeRule.onNodeWithContentDescription("Назад").performClick()
        composeRule.waitForIdle()
    }

    private fun seedDemoData() {
        val app = composeRule.activity.application as BudgetApp
        val repo = app.repository
        val prev = today.minusMonths(1)
        runBlocking {
            repo.addIncome(prev.withDayOfMonth(5), 180_000_00L, 11, "Зарплата за прошлый месяц")
            // Extra income keeps the free balance at 39 000 ₽ after adding the demo savings jar.
            repo.addIncome(prev.withDayOfMonth(4), 25_000_00L, 13, "Премия")
            repo.addExpense(prev.withDayOfMonth(8), 35_000_00L, 2, "Аренда")
            repo.addExpense(prev.withDayOfMonth(10), 18_000_00L, 1, "Продукты")
            repo.addExpense(prev.withDayOfMonth(14), 7_000_00L, 3, "Бензин")
            repo.addExpense(prev.withDayOfMonth(18), 6_000_00L, 9, "Кино и кафе")
            repo.addExpense(prev.withDayOfMonth(22), 3_000_00L, 4, "Связь и интернет")

            repo.addIncome(today.withDayOfMonth(10), 25_000_00L, 13, "Подработка")
            repo.addExpense(today.withDayOfMonth(12), 15_000_00L, 1, "Продукты")
            repo.addExpense(today.withDayOfMonth(15), 4_000_00L, 3, "Транспорт")
            repo.addExpense(today.withDayOfMonth(18), 3_500_00L, 9, "Кафе")
            repo.addExpense(today.withDayOfMonth(20), 2_500_00L, 5, "Аптека")

            repo.saveSalarySchedule(150_000_00L, 1, true)

            val nextJan = LocalDate.of(today.year + 1, 1, 15)
            val nextAug = LocalDate.of(today.year + 1, 8, 15)
            val education = repo.createFund(
                "Обучение", "Вуз: взнос в январе и августе", listOf(
                    PayoutDraft(title = "Январь", amount = 70_000_00L, firstDueDate = nextJan, recurrence = Recurrence.YEARLY, categoryId = 6),
                    PayoutDraft(title = "Август", amount = 70_000_00L, firstDueDate = nextAug, recurrence = Recurrence.YEARLY, categoryId = 6)
                )
            )
            repo.reserveToFund(education, 45_000_00L, today.minusDays(3), "С декабрьской зарплаты")

            val vacation = repo.createFund("Отпуск", "Поездка летом", emptyList())
            repo.reserveToFund(vacation, 12_000_00L, today.minusDays(2))

            val jar = repo.createSavingsJar(
                name = "Отпуск на море", note = "Большая поездка летом",
                targetAmount = 100_000_00L, monthlyAmount = 10_000_00L,
                targetDate = today.plusMonths(8),
                goals = listOf(
                    SavingsGoalDraft("Квартира", 10_000_00L),
                    SavingsGoalDraft("Билеты", 40_000_00L),
                    SavingsGoalDraft("Еда", 30_000_00L),
                    SavingsGoalDraft("Развлечения", 20_000_00L)
                )
            )
            repo.depositToSavingsJar(jar, 25_000_00L, today.minusDays(2), "С декабрьской зарплаты")

            val mandatory = Money.annuityPayment(250_000_00L, 1550L, 24)
            val credit = repo.createCredit(
                name = "Автокредит", balance = 250_000_00L, annualRateBp = 1550L,
                mandatoryPayment = mandatory, plannedExtra = 5_000_00L,
                nextDueDate = today.plusDays(1)
            )
            repo.reserveToCredit(credit, 15_000_00L, today.minusDays(1))

            repo.createPersonDebt(
                personName = "Иван", direction = DebtDirection.OWED_BY_ME,
                note = "Наличными, 31-го числа", principal = 30_000_00L, annualRateBp = 0L,
                mode = PersonDebtMode.ANNUITY, startDate = today.minusMonths(1),
                nextPaymentDate = today.plusDays(2), endDate = today.plusDays(2).plusMonths(9)
            )

            val mariaNext = LocalDate.of(today.year + 1, 1, 15)
            repo.createPersonDebt(
                personName = "Мария", direction = DebtDirection.OWED_TO_ME,
                note = "Переводом на карту", principal = 50_000_00L, annualRateBp = 1200L,
                mode = PersonDebtMode.INTEREST_ONLY, startDate = today.minusMonths(2),
                nextPaymentDate = mariaNext, endDate = mariaNext.plusMonths(5)
            )
        }
        composeRule.waitForIdle()
        waitText("39\u00A0000\u00A0₽", substring = true)
    }

    @Test
    fun fullUiTour() {
        seedDemoData()
        waitText("Пришла зарплата?")
        snapshot("01-overview-top.png")

        scrollToText("Фонды")
        snapshot("02-overview-funds.png")
        scrollToText("Мне должны")
        snapshot("03-overview-debts.png")

        // Plans: funds / savings jar / credits / people
        clickText("Планы")
        waitText("Обучение")
        snapshot("04-plans-funds.png")
        clickText("Копилка")
        waitText("Отпуск на море")
        snapshot("plans-jar.png")
        clickText("Отпуск на море")
        waitText("План накоплений")
        snapshot("jar-detail.png")
        clickTextScrolled("Потратить")
        waitText("Потратить из копилки")
        snapshot("jar-spend-sheet.png")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Потратить из копилки")
        clickBackArrow()
        waitText("Отпуск на море")
        clickText("Кредиты")
        waitText("Автокредит")
        snapshot("05-plans-credits.png")
        clickText("Автокредит")
        waitText("График платежей", timeout = 12_000)
        scrollToText("Остаток основного долга")
        snapshot("06-credit-top.png")
        scrollToText("График платежей")
        snapshot("07-credit-schedule.png")

        // Skip early payment: preview and confirm
        clickTextScrolled("Пропустить досрочный в этом месяце")
        waitText("Досрочный взнос увеличится", substring = true)
        snapshot("08-credit-skip-preview.png")
        composeRule.onNodeWithTag("credit_pay_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitText("Платёж записан", substring = true)
        scrollToText("Отменить последний платёж")
        snapshot("09-credit-after-payment.png")
        clickBackArrow()
        waitText("Автокредит")

        // People tab and person debt
        clickText("Людям")
        waitText("Иван")
        snapshot("10-plans-people.png")
        clickText("Иван")
        waitText("Как платить")
        snapshot("11-person-debt-top.png")
        clickTextScrolled("Оплатить ", substring = true)
        waitText("Платёж по графику")
        snapshot("12-person-debt-pay-sheet.png")
        composeRule.onNodeWithContentDescription("Закрыть").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitText("Как платить")
        scrollToText("График платежей")
        snapshot("13-person-debt-schedule.png")
        clickBackArrow()
        waitText("Иван")

        // Funds
        clickText("Фонды")
        waitText("Обучение")
        clickText("Обучение")
        waitText("План выплат")
        snapshot("14-fund-detail-top.png")
        scrollToText("История фонда")
        snapshot("15-fund-detail-lower.png")
        clickBackArrow()
        waitText("Отпуск")

        // Operations
        clickText("Операции")
        waitText("Переводы")
        snapshot("16-operations.png")
        clickText("Переводы")
        snapshot("17-operations-transfers.png")

        // Reports
        clickText("Итоги")
        waitText("Главное")
        snapshot("18-reports-month.png")
        scrollToText("Динамика по дням")
        swipeListUp()
        snapshot("19-reports-month-dynamics.png")
        scrollToText("Структура")
        waitText("Нажмите на сектор", substring = true)
        snapshot("reports-donut.png")
        scrollToText("Итоги")
        clickText("Год")
        composeRule.waitForIdle()
        snapshot("20-reports-year-top.png")
        scrollToText("Динамика по месяцам")
        snapshot("21-reports-year-dynamics.png")
        scrollToText("Итоги")
        clickText("Период")
        waitText("Начало периода")
        snapshot("22-reports-custom.png")

        // Settings
        clickText("Обзор")
        composeRule.waitForIdle()
        scrollToText("Свободно сейчас")
        waitText("Пришла зарплата?")
        composeRule.onNodeWithContentDescription("Настройки").performClick()
        composeRule.waitForIdle()
        waitText("Настройки")
        snapshot("23-settings-top.png")
        scrollToText("Категории")
        snapshot("24-settings-categories.png")
        scrollToText("Выгрузить историю для ИИ", substring = true)
        clickText("Выгрузить историю для ИИ (Markdown)")
        waitText("История для ИИ")
        waitText("Что попадёт в документ")
        snapshot("settings-ai-export.png")
        composeRule.onNodeWithContentDescription("Закрыть").performClick()
        composeRule.waitForIdle()
        waitGone("Что попадёт в документ")
        scrollToText("О приложении")
        snapshot("25-settings-about.png")
    }
}
