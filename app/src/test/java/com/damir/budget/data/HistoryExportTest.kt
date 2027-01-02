package com.damir.budget.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.Recurrence
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HistoryExportTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: BudgetRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.SeedCallback())
            .allowMainThreadQueries()
            .build()
        repo = BudgetRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `markdown export contains summary, all sections, comments and only selected period`() = runBlocking {
        repo.addIncome(LocalDate.of(2027, 1, 10), 150_000_00L, 11, "Зарплата за январь")
        repo.addIncome(LocalDate.of(2027, 2, 5), 20_000_00L, 13, "Подработка")
        repo.addExpense(LocalDate.of(2027, 1, 12), 15_000_00L, 1, "Большая закупка в январе")
        repo.addExpense(LocalDate.of(2027, 2, 8), 4_000_00L, 9, "Кино с друзьями")
        // Outside the selected period — must not appear in the document.
        repo.addExpense(LocalDate.of(2025, 12, 1), 999_00L, 1, "Старая покупка")

        val fundId = repo.createFund(
            "Обучение", "Вуз", listOf(
                PayoutDraft(
                    title = "Весенний взнос", amount = 70_000_00L,
                    firstDueDate = LocalDate.of(2027, 3, 1), recurrence = Recurrence.YEARLY, categoryId = 6
                )
            )
        )
        repo.reserveToFund(fundId, 20_000_00L, LocalDate.of(2027, 1, 15), "С декабрьской зарплаты")

        val jarId = repo.createSavingsJar(
            "Отпуск", "Поездка летом", 100_000_00L, 10_000_00L, LocalDate.of(2027, 12, 1),
            listOf(
                SavingsGoalDraft("Квартира", 10_000_00L),
                SavingsGoalDraft("Билеты", 40_000_00L),
                SavingsGoalDraft("Еда", 30_000_00L),
                SavingsGoalDraft("Развлечения", 20_000_00L)
            )
        )
        repo.depositToSavingsJar(jarId, 25_000_00L, LocalDate.of(2027, 1, 20), "Отложил с зарплаты")
        repo.spendFromSavingsJar(jarId, 4_000_00L, 9L, LocalDate.of(2027, 2, 9), "Билеты на концерт")

        val creditId = repo.createCredit(
            name = "Авто", balance = 100_000_00L, annualRateBp = 0L,
            mandatoryPayment = 10_000_00L, plannedExtra = 0L,
            nextDueDate = LocalDate.of(2027, 2, 1)
        )
        repo.payCredit(creditId, 0L, LocalDate.of(2027, 2, 1), "Платёж по графику")

        val debtId = repo.createPersonDebt(
            personName = "Мама", direction = DebtDirection.OWED_BY_ME, note = "Без процентов",
            principal = 30_000_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
            startDate = LocalDate.of(2027, 1, 1), nextPaymentDate = LocalDate.of(2027, 2, 10),
            endDate = LocalDate.of(2027, 5, 10)
        )
        repo.payPersonDebt(debtId, 10_000_00L, LocalDate.of(2027, 2, 10), "Переводом")

        repo.saveSalarySchedule(150_000_00L, 1, true)
        repo.confirmSalary(150_000_00L, LocalDate.of(2027, 2, 2), "Пришла полностью")
        repo.skipSalaryMonth("2027-03")

        val from = LocalDate.of(2027, 1, 1)
        val to = LocalDate.of(2027, 2, 28)
        val generatedAt = LocalDate.of(2027, 2, 20)
        val md = repo.exportHistoryMarkdown(from, to, generatedAt = generatedAt, appVersion = "1.2.0-test")
            .replace('\u00A0', ' ')

        // Header and summary
        assertTrue(md.startsWith("# Финансовая история бюджета"))
        assertTrue(md.contains("- **Период:** 1 янв 2027 — 28 фев 2027"))
        assertTrue(md.contains("- **Приложение:** Бюджет 1.2.0-test"))
        assertTrue(md.contains("## 1. Сводка за период"))
        // 150 000 (январская зарплата) + 20 000 (подработка) + 150 000 (подтверждённая зарплата за февраль) = 320 000
        assertTrue(md.contains("- Доходы: **320 000 ₽**"))
        // 15 000 расход + 4 000 трата из копилки + 10 000 платёж по кредиту + 10 000 платёж по долгу + 4 000 кино = 43 000 ₽
        assertTrue(md.contains("- Расходы: **43 000 ₽**"))
        assertTrue(md.contains("- Доходы минус расходы: **277 000 ₽**"))
        assertTrue(md.contains("- Пополнено резервов (фонды, копилки, кредиты, долги): 45 000 ₽"))
        assertTrue(md.contains("## 2. Текущее состояние"))

        // Categories and monthly dynamics
        assertTrue(md.contains("## 3. Категории за период"))
        assertTrue(md.contains("| Продукты | 15 000 ₽ |"))
        assertTrue(md.contains("| Зарплата | 300 000 ₽ |"))
        assertTrue(md.contains("## 4. Динамика по месяцам"))
        assertTrue(md.contains("| Январь 2027 | 150 000 ₽ | 15 000 ₽ |"))
        assertTrue(md.contains("| Февраль 2027 | 170 000 ₽ | 28 000 ₽ |"))

        // Operations with comments and no out-of-period data
        assertTrue(md.contains("## 5. Все операции за период"))
        assertTrue(md.contains("Большая закупка в январе"))
        assertTrue(md.contains("Кино с друзьями"))
        assertTrue(md.contains("Отложил с зарплаты"))
        assertTrue(md.contains("Билеты на концерт"))
        assertTrue(md.contains("Платёж по графику"))
        assertTrue(md.contains("Переводом"))
        assertFalse(md.contains("Старая покупка"))
        // The old expense is outside the operations list, though it correctly affects the free
        // balance carried into the period.
        assertTrue(md.contains("- Свободные деньги на начало периода: −999 ₽"))
        assertTrue(md.contains("Пополнение копилки"))
        assertTrue(md.contains("Трата из копилки"))

        // Fund
        assertTrue(md.contains("## 6. Фонды"))
        assertTrue(md.contains("### Фонд «Обучение»"))
        assertTrue(md.contains("- Текущий баланс: **20 000 ₽**"))
        assertTrue(md.contains("«Весенний взнос» — 70 000 ₽, первая дата 1 мар 2027, повтор: Каждый год, категория: «Обучение»"))
        assertTrue(md.contains("- Движения за период:"))
        assertTrue(md.contains("С декабрьской зарплаты"))

        // Savings jar
        assertTrue(md.contains("## 7. Копилки"))
        assertTrue(md.contains("### Копилка «Отпуск»"))
        assertTrue(md.contains("- Цель: 100 000 ₽; накоплено: **21 000 ₽** (21%)"))
        assertTrue(md.contains("- Осталось накопить: 79 000 ₽"))
        assertTrue(md.contains("- Ежемесячный взнос: 10 000 ₽; в этом месяце внесено 0 ₽"))
        assertTrue(md.contains("- Дата цели: 1 дек 2027; чтобы успеть, нужно"))
        assertTrue(md.contains("«Билеты» — 8 400 ₽ из 40 000 ₽ (21%), ещё нужно 31 600 ₽"))
        assertTrue(md.contains("«Квартира» — 2 100 ₽ из 10 000 ₽ (21%), ещё нужно 7 900 ₽"))
        assertTrue(md.contains("Операции за период:"))

        // Credit
        assertTrue(md.contains("## 8. Кредиты"))
        assertTrue(md.contains("### Кредит «Авто»"))
        assertTrue(md.contains("- Текущий остаток основного долга: **90 000 ₽**"))
        assertTrue(md.contains("платёж 10 000 ₽ (обязательный 10 000 ₽, проценты 0 ₽, досрочно 0 ₽, основной долг 10 000 ₽)"))
        assertTrue(md.contains("остаток после: 90 000 ₽"))
        assertTrue(md.contains("Платёж по графику"))

        // Person debt
        assertTrue(md.contains("## 9. Долги людям"))
        assertTrue(md.contains("### Долг: Мама"))
        assertTrue(md.contains("- Направление: Я должен"))
        assertTrue(md.contains("- Текущий остаток основного долга: **20 000 ₽**"))
        assertTrue(md.contains("- Заметка: Без процентов"))
        assertTrue(md.contains("платёж 10 000 ₽ (проценты 0 ₽, основной долг 10 000 ₽); остаток после: 20 000 ₽"))

        // Salary
        assertTrue(md.contains("## 10. Зарплата"))
        assertTrue(md.contains("- Ожидаемая сумма: 150 000 ₽"))
        assertTrue(md.contains("- Пропущенные месяцы: 2027-03"))
        assertTrue(md.contains("Пришла полностью"))

        // Counts for preview
        val counts = repo.historyExportCounts(from, to)
        assertEquals(10, counts.operations) // 9 seeded above + salary confirmation (2nd income on Feb 1)
        assertEquals(1, counts.funds)
        assertEquals(1, counts.jars)
        assertEquals(1, counts.credits)
        assertEquals(1, counts.debts)

        // A single-month period omits the monthly dynamics table.
        val oneMonth = repo.exportHistoryMarkdown(
            LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28),
            generatedAt = generatedAt, appVersion = "1.2.0-test"
        ).replace('\u00A0', ' ')
        assertTrue(oneMonth.contains("Период охватывает один месяц"))
        assertFalse(oneMonth.contains("Большая закупка в январе"))
    }
}
