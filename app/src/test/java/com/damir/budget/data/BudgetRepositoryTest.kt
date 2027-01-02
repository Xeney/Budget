package com.damir.budget.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.OverviewEngine
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.PlanNeedKind
import com.damir.budget.domain.Recurrence
import com.damir.budget.domain.ReportEngine
import com.damir.budget.domain.SavingsEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BudgetRepositoryTest {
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
    fun `seed categories, income, expense, adjustment and reports`() = runBlocking {
        val categories = repo.categories.first()
        assertEquals(13, categories.size)
        assertEquals(0L, db.dao().getFreeBalance())

        val d = LocalDate.of(2026, 1, 10)
        repo.addIncome(d, 100_000_00L, 11, "зарплата")
        repo.addExpense(d.plusDays(1), 30_000_00L, 1, "продукты")
        repo.addExpense(d.plusDays(2), 5_000_00L, 3, "метро")
        repo.adjustFreeBalance(70_000_00L, "старт")
        assertEquals(70_000_00L, db.dao().getFreeBalance())

        val ops = repo.operations.first()
        val report = ReportEngine.buildReport(ops, categories, d, d.plusDays(5))
        assertEquals(100_000_00L, report.totals.income)
        assertEquals(35_000_00L, report.totals.expense)
        assertEquals(65_000_00L, report.totals.balance)
        assertEquals(2, report.expenseByCategory.size)
        assertEquals("Продукты", report.expenseByCategory.first().name)

        // Adjustment is not counted as income.
        val all = ReportEngine.buildReport(ops, categories, d.minusDays(1), d.plusDays(5))
        assertEquals(100_000_00L, all.totals.income)
        assertEquals(65_000_00L, all.totals.balance)
        assertEquals(31, ReportEngine.buildReport(ops, categories, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)).bars.size)
    }

    @Test
    fun `fund reserve, payout and delete payout`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 200_000_00L, 13)
        val fundId = repo.createFund(
            "Обучение", "вуз", listOf(
                PayoutDraft(
                    title = "Январь", amount = 70_000_00L,
                    firstDueDate = LocalDate.of(2027, 1, 15), recurrence = Recurrence.YEARLY, categoryId = 6
                )
            )
        )
        repo.reserveToFund(fundId, 20_000_00L, LocalDate.of(2026, 12, 1))
        assertEquals(180_000_00L, db.dao().getFreeBalance())
        assertEquals(20_000_00L, db.dao().getFund(fundId)!!.balance)

        val rule = db.dao().getRulesForFund(fundId).first()
        repo.payFundPayout(
            fundId, rule.id, LocalDate.of(2027, 1, 15), 70_000_00L,
            LocalDate.of(2027, 1, 15), 6, "оплата"
        )
        assertEquals(130_000_00L, db.dao().getFreeBalance())
        assertEquals(0L, db.dao().getFund(fundId)!!.balance)

        val report = ReportEngine.buildReport(
            repo.operations.first(), repo.categories.first(),
            LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 31)
        )
        assertEquals(70_000_00L, report.totals.expense)
        assertEquals(20_000_00L, report.totals.reserveIn)
        assertEquals(20_000_00L, report.totals.reserveOut)
        assertEquals("Обучение", report.expenseByCategory.first().name)

        // Paid occurrence is remembered; a second payment for the same due date is rejected.
        val nextDates = db.dao().getPaidPayoutDates(rule.id)
        assertEquals(listOf(LocalDate.of(2027, 1, 15)), nextDates)
        var rejected = false
        try {
            repo.payFundPayout(fundId, rule.id, LocalDate.of(2027, 1, 15), 10_000_00L, LocalDate.of(2027, 1, 16), 6)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)

        // Deleting the payout operation returns its reserve part to the fund and restores free money.
        val payoutOp = repo.operations.first().first { it.kind == OpKind.FUND_PAYOUT }
        repo.deleteOperation(payoutOp.id)
        assertEquals(20_000_00L, db.dao().getFund(fundId)!!.balance)
        assertEquals(180_000_00L, db.dao().getFreeBalance())
        assertTrue(db.dao().getPaidPayoutDates(rule.id).isEmpty())
    }

    @Test
    fun `credit skip early redistribution, cancel and delete`() = runBlocking {
        repo.addIncome(LocalDate.of(2025, 12, 1), 500_000_00L, 13)
        val creditId = repo.createCredit(
            name = "Кредит", balance = 120_000_00L, annualRateBp = 0L,
            mandatoryPayment = 5_000_00L, plannedExtra = 5_000_00L,
            nextDueDate = LocalDate.of(2026, 1, 15)
        )
        var credit = db.dao().getCredit(creditId)!!
        assertEquals(12, credit.targetPeriods)

        repo.reserveToCredit(creditId, 10_000_00L, LocalDate.of(2025, 12, 20))
        assertEquals(490_000_00L, db.dao().getFreeBalance())
        assertEquals(10_000_00L, db.dao().getCredit(creditId)!!.reserved)

        // Skip early payment this month: 5 000 mandatory is paid from the reserve.
        val payment = repo.payCredit(creditId, 0L, LocalDate.of(2026, 1, 15), "без досрочного")
        assertEquals(5_000_00L, payment.totalPaid)
        assertEquals(5_000_00L, payment.reserveUsed)
        assertEquals(0L, payment.freePaid)
        credit = db.dao().getCredit(creditId)!!
        assertEquals(115_000_00L, credit.balance)
        assertEquals(5_454_55L, credit.plannedExtra)
        assertEquals(11, credit.targetPeriods)
        assertEquals(1, credit.paidPeriods)
        assertEquals(5_000_00L, credit.reserved)
        assertEquals(490_000_00L, db.dao().getFreeBalance())
        assertEquals(LocalDate.of(2026, 12, 15), credit.toPlanState().plannedPayoffDate)
        assertFalse(payment.targetShifted)

        // Cancel last payment -> everything is restored, reserve goes back up.
        repo.cancelLastCreditPayment(creditId, payment.id)
        credit = db.dao().getCredit(creditId)!!
        assertEquals(120_000_00L, credit.balance)
        assertEquals(5_000_00L, credit.plannedExtra)
        assertEquals(12, credit.targetPeriods)
        assertEquals(0, credit.paidPeriods)
        assertEquals(10_000_00L, credit.reserved)
        assertEquals(490_000_00L, db.dao().getFreeBalance())
        assertEquals(0, db.dao().getCreditPayments(creditId).size)

        // Cannot delete while money is reserved.
        var blocked = false
        try {
            repo.deleteCredit(creditId)
        } catch (e: IllegalArgumentException) {
            blocked = true
        }
        assertTrue(blocked)
        repo.releaseFromCredit(creditId, 10_000_00L)
        assertEquals(500_000_00L, db.dao().getFreeBalance())
        repo.deleteCredit(creditId)
        assertNull(db.dao().getCredit(creditId))
        assertEquals(500_000_00L, db.dao().getFreeBalance())
        assertEquals(1, repo.operations.first().size) // only the opening income remains
    }

    @Test
    fun `loan received is not income and is reverted with credit deletion`() = runBlocking {
        val id = repo.createCredit(
            name = "Займ", balance = 50_000_00L, annualRateBp = 1200L,
            mandatoryPayment = 2_000_00L, plannedExtra = 1_000_00L,
            nextDueDate = LocalDate.of(2026, 2, 1), addToFree = true,
            loanDate = LocalDate.of(2026, 1, 1)
        )
        assertEquals(50_000_00L, db.dao().getFreeBalance())
        val ops = repo.operations.first()
        assertEquals(1, ops.size)
        assertEquals(OpKind.LOAN_RECEIVED, ops.first().kind)
        assertEquals(0L, ops.first().incomeAmount)
        val report = ReportEngine.buildReport(ops, repo.categories.first(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(0L, report.totals.income)
        repo.deleteCredit(id)
        assertEquals(0L, db.dao().getFreeBalance())
        assertTrue(repo.operations.first().isEmpty())
    }

    @Test
    fun `credit max early payment closes credit and returns excess reserve`() = runBlocking {
        repo.addIncome(LocalDate.of(2025, 12, 1), 200_000_00L, 13)
        val id = repo.createCredit(
            name = "Кредит", balance = 10_000_00L, annualRateBp = 1200L,
            mandatoryPayment = 1_000_00L, plannedExtra = 0L,
            nextDueDate = LocalDate.of(2026, 1, 15)
        )
        // Reserve more than the whole payoff (+ interest).
        repo.reserveToCredit(id, 15_000_00L)
        assertEquals(185_000_00L, db.dao().getFreeBalance())
        val defaults = com.damir.budget.domain.CreditEngine.paymentDefaults(db.dao().getCredit(id)!!.toPlanState())
        val p = repo.payCredit(id, defaults.maxEarly, LocalDate.of(2026, 1, 15))
        val credit = db.dao().getCredit(id)!!
        assertTrue(credit.closed)
        assertEquals(0L, credit.balance)
        assertEquals(0L, credit.reserved)
        // After closing, everything not spent is free again: 200 000 - (10 000 + 100 interest) = 189 900
        assertEquals(189_900_00L, db.dao().getFreeBalance())
        assertEquals(100_00L, p.interest)
        // Cancel restores the reserve that was used for the payment (the released excess stays free).
        repo.cancelLastCreditPayment(id, p.id)
        val reopened = db.dao().getCredit(id)!!
        assertFalse(reopened.closed)
        assertEquals(10_000_00L, reopened.balance)
        assertEquals(p.reserveUsed, reopened.reserved)
        repo.releaseFromCredit(id, reopened.reserved)
        repo.deleteCredit(id)
        assertEquals(200_000_00L, db.dao().getFreeBalance())
    }

    @Test
    fun `person debt receivable tracks interest separately and cancellation restores state`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 100_000_00L, 13)
        val id = repo.createPersonDebt(
            personName = "Аня", direction = DebtDirection.OWED_TO_ME, note = "без процентов",
            principal = 12_000_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
            startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = LocalDate.of(2026, 1, 31),
            endDate = LocalDate.of(2026, 12, 31), moveMoney = true, movementDate = LocalDate.of(2026, 1, 1)
        )
        assertEquals(88_000_00L, db.dao().getFreeBalance())

        val payment = repo.payPersonDebt(id, 1_000_00L, LocalDate.of(2026, 1, 31))
        assertFalse(payment.closed)
        assertEquals(89_000_00L, db.dao().getFreeBalance())
        val debt = db.dao().getPersonDebt(id)!!
        assertEquals(11_000_00L, debt.principalBalance)
        assertEquals(LocalDate.of(2026, 2, 28), debt.nextPaymentDate)
        val op = repo.operations.first().first { it.personDebtPaymentId == payment.id }
        assertEquals(0L, op.incomeAmount) // principal returned is not income
        assertEquals(OpKind.PERSON_DEBT_COLLECTION, op.kind)
        val report = ReportEngine.buildReport(repo.operations.first(), repo.categories.first(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        assertEquals(100_000_00L, report.totals.income)
        assertEquals(0L, report.totals.expense)

        repo.cancelLastPersonDebtPayment(id, payment.id)
        assertEquals(88_000_00L, db.dao().getFreeBalance())
        assertEquals(12_000_00L, db.dao().getPersonDebt(id)!!.principalBalance)
        assertEquals(0, db.dao().getPersonDebtPayments(id).size)

        repo.deletePersonDebt(id)
        assertEquals(100_000_00L, db.dao().getFreeBalance())
        assertNull(db.dao().getPersonDebt(id))
    }

    @Test
    fun `person debt payable uses reserve and counts interest income correctly when reversed`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 100_000_00L, 11)
        val payable = repo.createPersonDebt(
            personName = "Иван", direction = DebtDirection.OWED_BY_ME, note = "",
            principal = 10_000_00L, annualRateBp = 1200L, mode = PersonDebtMode.INTEREST_ONLY,
            startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = LocalDate.of(2026, 1, 15),
            endDate = LocalDate.of(2026, 6, 15), moveMoney = true, movementDate = LocalDate.of(2026, 1, 1)
        )
        assertEquals(110_000_00L, db.dao().getFreeBalance())
        repo.reserveToPersonDebt(payable, 2_000_00L)
        assertEquals(108_000_00L, db.dao().getFreeBalance())

        // 12% годовых от 10 000 ₽ = 100 ₽ процентов в месяц.
        val p = repo.payPersonDebt(payable, 100_00L, LocalDate.of(2026, 1, 15))
        assertEquals(100_00L, p.interestPart)
        assertEquals(100_00L, p.reserveUsed)
        assertEquals(108_000_00L, db.dao().getFreeBalance())
        assertEquals(1_900_00L, db.dao().getPersonDebt(payable)!!.reserved)
        assertEquals(10_000_00L, db.dao().getPersonDebt(payable)!!.principalBalance)
        val op = repo.operations.first().first { it.personDebtPaymentId == p.id }
        assertEquals(100_00L, op.expenseAmount)
        assertEquals(0L, op.incomeAmount)

        // Receivable with interest: interest part becomes income.
        val receivable = repo.createPersonDebt(
            personName = "Мария", direction = DebtDirection.OWED_TO_ME, note = "",
            principal = 10_000_00L, annualRateBp = 1200L, mode = PersonDebtMode.INTEREST_ONLY,
            startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = LocalDate.of(2026, 1, 15),
            endDate = LocalDate.of(2026, 6, 15)
        )
        val r = repo.payPersonDebt(receivable, 100_00L, LocalDate.of(2026, 1, 15))
        assertEquals(100_00L, r.interestPart)
        val rop = repo.operations.first().first { it.personDebtPaymentId == r.id }
        assertEquals(100_00L, rop.incomeAmount)
        assertEquals(100_00L, rop.freeDelta)
    }

    @Test
    fun `salary schedule asks, confirms once and can be undone`() = runBlocking {
        repo.saveSalarySchedule(80_000_00L, 5, true)
        val jan5 = LocalDate.of(2026, 1, 5)
        var snap = repo.reminderSnapshot(jan5)
        assertEquals(80_000_00L, snap.pendingSalaryExpected)
        assertEquals(5, snap.salaryDay)
        assertNull(repo.reminderSnapshot(LocalDate.of(2026, 1, 4)).pendingSalaryExpected)

        val opId = repo.confirmSalary(82_000_00L, today = LocalDate.of(2026, 1, 7), note = "премия")
        val op = db.dao().getOperation(opId)!!
        assertEquals("2026-01-05", op.date.toString())
        assertEquals("2026-01", op.salaryMonthKey)
        assertEquals(82_000_00L, db.dao().getFreeBalance())
        assertNull(repo.reminderSnapshot(LocalDate.of(2026, 1, 8)).pendingSalaryExpected)

        var second = false
        try {
            repo.confirmSalary(80_000_00L, today = LocalDate.of(2026, 1, 8))
        } catch (e: IllegalArgumentException) {
            second = true
        }
        assertTrue(second)

        // Deleting the confirmed salary opens the question again.
        repo.deleteOperation(opId)
        assertEquals(80_000_00L, repo.reminderSnapshot(LocalDate.of(2026, 1, 8)).pendingSalaryExpected)

        // Skip closes the question for this month; next month asks again.
        repo.skipSalaryMonth("2026-01")
        assertNull(repo.reminderSnapshot(LocalDate.of(2026, 1, 8)).pendingSalaryExpected)
        assertEquals(80_000_00L, repo.reminderSnapshot(LocalDate.of(2026, 2, 5)).pendingSalaryExpected)
        repo.resetSalarySkip("2026-01")
        assertEquals(80_000_00L, repo.reminderSnapshot(LocalDate.of(2026, 1, 8)).pendingSalaryExpected)
    }

    @Test
    fun `categories are validated and protected`() = runBlocking {
        val custom = repo.addCategory("Кафе", CategoryType.EXPENSE)
        var duplicate = false
        try {
            repo.addCategory("кафе", CategoryType.EXPENSE)
        } catch (e: IllegalArgumentException) {
            duplicate = true
        }
        assertTrue(duplicate)
        // Same name for income is allowed.
        repo.addCategory("Кафе", CategoryType.INCOME)

        var systemDelete = false
        try {
            repo.deleteCategory(1)
        } catch (e: IllegalArgumentException) {
            systemDelete = true
        }
        assertTrue(systemDelete)

        repo.addExpense(LocalDate.of(2026, 1, 1), 500_00L, custom)
        var usedDelete = false
        try {
            repo.deleteCategory(custom)
        } catch (e: IllegalArgumentException) {
            usedDelete = true
        }
        assertTrue(usedDelete)
        repo.deleteOperation(repo.operations.first().first().id)
        repo.deleteCategory(custom)
        assertTrue(repo.categories.first().none { it.id == custom })
    }

    @Test
    fun `backup json restores full state and csv exports operations`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 150_000_00L, 11)
        val fundId = repo.createFund("Отпуск", "", emptyList())
        repo.reserveToFund(fundId, 30_000_00L, LocalDate.of(2026, 1, 2))
        val creditId = repo.createCredit("Кредит", 50_000_00L, 1200L, 5_000_00L, 1_000_00L, LocalDate.of(2026, 2, 1))
        repo.payCredit(creditId, 1_000_00L, LocalDate.of(2026, 2, 1))
        val payable = repo.createPersonDebt(
            "Иван", DebtDirection.OWED_BY_ME, "наличными", 10_000_00L, 0L, PersonDebtMode.ANNUITY,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1), LocalDate.of(2026, 5, 1)
        )
        repo.payPersonDebt(payable, 2_500_00L, LocalDate.of(2026, 2, 1))
        repo.saveSalarySchedule(90_000_00L, 10, true)

        val backup = repo.exportBackupJson()
        assertTrue(backup.contains("\"version\": 2"))
        val beforeOps = repo.operations.first().size
        val beforeFree = db.dao().getFreeBalance()

        // Mutate state, then restore.
        repo.addExpense(LocalDate.of(2026, 2, 2), 5_000_00L, 1)
        repo.releaseFromFund(fundId, 10_000_00L)
        repo.setCreditExtra(creditId, 2_000_00L)
        assertEquals(beforeOps + 2, repo.operations.first().size) // expense + release

        // Simulate an old backup where a manual balance edit inflated the progress base.
        val legacyBackup = backup.replace("\"initialPrincipal\": 1000000", "\"initialPrincipal\": 1250000")
        assertTrue(legacyBackup != backup)
        repo.importBackupJson(legacyBackup)
        assertEquals(10_000_00L, db.dao().getPersonDebt(payable)!!.initialPrincipal)
        assertEquals(beforeOps, repo.operations.first().size)
        assertEquals(beforeFree, db.dao().getFreeBalance())
        assertNotNull(db.dao().getCredit(creditId))
        assertEquals(1_000_00L, db.dao().getCredit(creditId)!!.plannedExtra)
        assertEquals(1, db.dao().getCreditPayments(creditId).size)
        assertEquals(7_500_00L, db.dao().getPersonDebt(payable)!!.principalBalance)
        assertEquals(30_000_00L, db.dao().getFund(fundId)!!.balance)
        assertEquals(90_000_00L, db.dao().getSalarySchedule()!!.expectedAmount)

        var invalid = false
        try {
            repo.importBackupJson("{ not json")
        } catch (e: IllegalArgumentException) {
            invalid = true
        }
        assertTrue(invalid)

        val csv = repo.exportOperationsCsv()
        assertTrue(csv.contains("Дата;Тип;Название"))
        assertTrue(csv.contains("Кредит"))
        assertTrue(csv.contains("Зарплата"))
    }

    @Test
    fun `editing debt balance down is not counted as repayment progress`() = runBlocking {
        // Initially 12 500 ₽, then agreed with mom to restate it to 10 000 ₽ (no payments yet).
        val next = LocalDate.of(2026, 2, 1)
        val end = LocalDate.of(2026, 11, 1)
        val debtId = repo.createPersonDebt(
            personName = "Мама", direction = DebtDirection.OWED_BY_ME, note = "",
            principal = 12_500_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
            startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = next, endDate = end
        )
        repo.editPersonDebt(debtId, "Мама", "", 10_000_00L, 0L, PersonDebtMode.ANNUITY, LocalDate.of(2026, 1, 1), next, end)
        var debt = db.dao().getPersonDebt(debtId)!!
        assertEquals(10_000_00L, debt.principalBalance)
        assertEquals(10_000_00L, debt.initialPrincipal)
        assertEquals(0L, debt.initialPrincipal - debt.principalBalance) // 0% repaid, not 20%

        // Reserving money still does not change the debt or progress.
        repo.addIncome(LocalDate.of(2026, 1, 15), 20_000_00L, 13)
        repo.reserveToPersonDebt(debtId, 10_000_00L, LocalDate.of(2026, 1, 15))
        debt = db.dao().getPersonDebt(debtId)!!
        assertEquals(10_000_00L, debt.principalBalance)
        assertEquals(10_000_00L, debt.initialPrincipal)
        assertEquals(10_000_00L, debt.reserved)

        // Only a recorded payment reduces the debt and fills progress to 100%.
        repo.payPersonDebt(debtId, 10_000_00L, next)
        debt = db.dao().getPersonDebt(debtId)!!
        assertTrue(debt.closed)
        assertEquals(0L, debt.principalBalance)
        assertEquals(10_000_00L, debt.initialPrincipal)
        assertEquals(10_000_00L, debt.initialPrincipal - debt.principalBalance)
    }

    @Test
    fun `manual balance edits preserve actually repaid principal for credit and person debt`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 200_000_00L, 13)

        // Credit: 100 000 ₽, paid 10 000 ₽, then balance restated to 80 000 ₽.
        val creditId = repo.createCredit(
            name = "Кредит", balance = 100_000_00L, annualRateBp = 0L,
            mandatoryPayment = 10_000_00L, plannedExtra = 0L, nextDueDate = LocalDate.of(2026, 2, 1)
        )
        val creditPayment = repo.payCredit(creditId, 0L, LocalDate.of(2026, 2, 1))
        assertEquals(10_000_00L, creditPayment.principalPaid)
        var credit = db.dao().getCredit(creditId)!!
        assertEquals(90_000_00L, credit.balance)
        assertEquals(10_000_00L, credit.initialPrincipal - credit.balance)

        repo.editCreditTerms(
            creditId = creditId, name = "Кредит", balance = 80_000_00L, annualRateBp = 0L,
            mandatoryPayment = 10_000_00L, plannedExtra = 0L, nextDueDate = LocalDate.of(2026, 3, 1)
        )
        credit = db.dao().getCredit(creditId)!!
        assertEquals(80_000_00L, credit.balance)
        assertEquals(90_000_00L, credit.initialPrincipal) // 80 000 остаток + 10 000 реально выплачено
        assertEquals(10_000_00L, credit.initialPrincipal - credit.balance)

        // Person debt: 12 500 ₽, paid 3 000 ₽, then balance restated to 8 000 ₽.
        val debtId = repo.createPersonDebt(
            personName = "Мама", direction = DebtDirection.OWED_BY_ME, note = "",
            principal = 12_500_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
            startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = LocalDate.of(2026, 1, 1),
            endDate = LocalDate.of(2026, 10, 1)
        )
        val debtPayment = repo.payPersonDebt(debtId, 3_000_00L, LocalDate.of(2026, 1, 1))
        assertEquals(3_000_00L, debtPayment.principalPart)
        var debt = db.dao().getPersonDebt(debtId)!!
        assertEquals(9_500_00L, debt.principalBalance)
        assertEquals(12_500_00L, debt.initialPrincipal)

        repo.editPersonDebt(
            debtId, "Мама", "", 8_000_00L, 0L, PersonDebtMode.ANNUITY,
            LocalDate.of(2026, 1, 1), debt.nextPaymentDate, debt.endDate
        )
        debt = db.dao().getPersonDebt(debtId)!!
        assertEquals(8_000_00L, debt.principalBalance)
        assertEquals(11_000_00L, debt.initialPrincipal) // 8 000 остаток + 3 000 реально выплачено
        assertEquals(3_000_00L, debt.initialPrincipal - debt.principalBalance)
    }

    @Test
    fun `savings jar common balance, proportional goals, spend and withdraw`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 200_000_00L, 13)
        val goals = listOf(
            SavingsGoalDraft("Квартира", 10_000_00L),
            SavingsGoalDraft("Билеты", 40_000_00L),
            SavingsGoalDraft("Еда", 30_000_00L),
            SavingsGoalDraft("Развлечения", 20_000_00L)
        )
        val jarId = repo.createSavingsJar(
            name = "Отпуск", note = "Поездка летом", targetAmount = 100_000_00L,
            monthlyAmount = 10_000_00L, targetDate = null, goals = goals
        )
        assertEquals(4, db.dao().getGoalsForJar(jarId).size)

        // Reject goals whose sum exceeds the jar target.
        var rejected = false
        try {
            repo.createSavingsJar(
                "Слишком много", "", 10_000_00L, 0L, null,
                listOf(SavingsGoalDraft("A", 6_000_00L), SavingsGoalDraft("B", 5_000_00L))
            )
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)

        repo.depositToSavingsJar(jarId, 25_000_00L, LocalDate.of(2026, 1, 2), "С зарплаты")
        var jar = db.dao().getSavingsJar(jarId)!!
        assertEquals(25_000_00L, jar.balance)
        assertEquals(175_000_00L, db.dao().getFreeBalance())
        var plan = SavingsEngine.plan(
            jar, db.dao().getGoalsForJar(jarId), repo.operations.first(), LocalDate.of(2026, 1, 15)
        )
        assertEquals(listOf(2_500_00L, 10_000_00L, 7_500_00L, 5_000_00L), plan.goals.map { it.saved })
        assertEquals(75_000_00L, plan.remaining)
        assertEquals(25_000_00L, plan.depositedThisMonth)

        // Deposit into the jar is a transfer, not an expense.
        var report = ReportEngine.buildReport(repo.operations.first(), repo.categories.first(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(0L, report.totals.expense)
        assertEquals(200_000_00L, report.totals.income)
        assertEquals(25_000_00L, report.totals.reserveIn)

        // Spending from the jar is an expense and does not touch free money.
        repo.spendFromSavingsJar(jarId, 4_000_00L, 9L, LocalDate.of(2026, 1, 5), "Кино")
        jar = db.dao().getSavingsJar(jarId)!!
        assertEquals(21_000_00L, jar.balance)
        assertEquals(175_000_00L, db.dao().getFreeBalance())
        val spent = repo.operations.first().first { it.kind == OpKind.SAVINGS_PAYOUT }
        assertEquals(4_000_00L, spent.expenseAmount)
        assertEquals(-4_000_00L, spent.reserveDelta)
        assertEquals(0L, spent.freeDelta)
        assertEquals("Развлечения", spent.categoryId?.let { id -> repo.categories.first().first { it.id == id }.name })
        report = ReportEngine.buildReport(repo.operations.first(), repo.categories.first(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(4_000_00L, report.totals.expense)
        assertEquals("Развлечения", report.expenseByCategory.single().name)

        // Returning money to free is neither income nor expense.
        repo.withdrawFromSavingsJar(jarId, 1_000_00L, LocalDate.of(2026, 1, 6), "Наличные")
        assertEquals(20_000_00L, db.dao().getSavingsJar(jarId)!!.balance)
        assertEquals(176_000_00L, db.dao().getFreeBalance())
        report = ReportEngine.buildReport(repo.operations.first(), repo.categories.first(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(4_000_00L, report.totals.expense)
        assertEquals(200_000_00L, report.totals.income)

        // Deleting the spend operation restores the jar and removes the expense.
        repo.deleteOperation(spent.id)
        assertEquals(24_000_00L, db.dao().getSavingsJar(jarId)!!.balance)
        assertEquals(176_000_00L, db.dao().getFreeBalance())
        report = ReportEngine.buildReport(repo.operations.first(), repo.categories.first(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(0L, report.totals.expense)
    }

    @Test
    fun `savings jar appears in plan only with target and monthly contribution`() = runBlocking {
        val today = LocalDate.now()
        repo.addIncome(today.minusDays(2), 100_000_00L, 13)
        val jarId = repo.createSavingsJar(
            name = "Отпуск", note = "", targetAmount = 100_000_00L,
            monthlyAmount = 10_000_00L, targetDate = null,
            goals = listOf(SavingsGoalDraft("Билеты", 50_000_00L))
        )
        repo.createSavingsJar("Без взноса", "", 50_000_00L, 0L, null, emptyList())
        val archivedId = repo.createSavingsJar("Архив", "", 100_000_00L, 5_000_00L, null, emptyList())
        repo.setSavingsJarArchived(archivedId, true)

        var needs = OverviewEngine.planNeeds(
            today, emptyList(), emptyList(), repo.operations.first(), emptyList(), emptyList(),
            repo.savingsJars.first()
        )
        assertEquals(1, needs.size)
        val need = needs.single()
        assertEquals(PlanNeedKind.SAVINGS_JAR, need.kind)
        assertEquals(jarId, need.refId)
        assertEquals(10_000_00L, need.amount)

        // Already deposited in this month reduces the remaining plan amount.
        repo.depositToSavingsJar(jarId, 4_000_00L, today, "")
        needs = OverviewEngine.planNeeds(
            today, emptyList(), emptyList(), repo.operations.first(), emptyList(), emptyList(),
            repo.savingsJars.first()
        )
        assertEquals(6_000_00L, needs.single().amount)

        // Plan allocation puts the remaining amount into the jar as a transfer.
        repo.allocatePlan(listOf(PlanAllocation(PlanNeedKind.SAVINGS_JAR, jarId, 6_000_00L)), today)
        assertEquals(10_000_00L, db.dao().getSavingsJar(jarId)!!.balance)
        assertEquals(90_000_00L, db.dao().getFreeBalance())
        val planOp = repo.operations.first().first { it.kind == OpKind.SAVINGS_IN && it.note == "По плану на месяц" }
        assertEquals(6_000_00L, planOp.amount)
        assertEquals(jarId, planOp.savingsJarId)
        needs = OverviewEngine.planNeeds(
            today, emptyList(), emptyList(), repo.operations.first(), emptyList(), emptyList(),
            repo.savingsJars.first()
        )
        // The monthly contribution for this month is fulfilled; the next month would show it again.
        assertTrue(needs.none { it.kind == PlanNeedKind.SAVINGS_JAR && it.refId == jarId })
    }

    @Test
    fun `savings jar archive, delete rules and backup roundtrip`() = runBlocking {
        repo.addIncome(LocalDate.of(2026, 1, 1), 50_000_00L, 13)
        val jarId = repo.createSavingsJar(
            "Копилка", "заметка", 30_000_00L, 5_000_00L, LocalDate.of(2026, 12, 31),
            listOf(SavingsGoalDraft("Цель", 20_000_00L))
        )
        repo.depositToSavingsJar(jarId, 5_000_00L, LocalDate.of(2026, 1, 2), "первый взнос")
        repo.setSavingsJarArchived(jarId, true)
        assertTrue(db.dao().getSavingsJar(jarId)!!.archived)
        // Archived jars cannot be topped up but can still be returned/spent.
        var rejected = false
        try {
            repo.depositToSavingsJar(jarId, 1_000_00L, LocalDate.of(2026, 1, 3))
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
        repo.withdrawFromSavingsJar(jarId, 1_000_00L, LocalDate.of(2026, 1, 4))
        assertEquals(4_000_00L, db.dao().getSavingsJar(jarId)!!.balance)

        val backup = repo.exportBackupJson()
        assertTrue(backup.contains("\"version\": 2"))
        assertTrue(backup.contains("savingsJars"))
        assertTrue(backup.contains("Цель"))
        repo.withdrawFromSavingsJar(jarId, 4_000_00L, LocalDate.of(2026, 1, 5))
        repo.importBackupJson(backup)
        val restored = db.dao().getSavingsJar(jarId)!!
        assertEquals(4_000_00L, restored.balance)
        assertEquals(30_000_00L, restored.targetAmount)
        assertTrue(restored.archived)
        assertEquals(LocalDate.of(2026, 12, 31), restored.targetDate)
        assertEquals(listOf("Цель"), db.dao().getGoalsForJar(jarId).map { it.name })
        assertEquals(1, repo.operations.first().count { it.savingsJarId == jarId && it.kind == OpKind.SAVINGS_IN })

        // A jar with money or history cannot be deleted; an empty jar can.
        rejected = false
        try {
            repo.deleteSavingsJar(jarId)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
        repo.withdrawFromSavingsJar(jarId, 4_000_00L, LocalDate.of(2026, 1, 6))
        // History still exists, so deletion is still refused even with zero balance.
        rejected = false
        try {
            repo.deleteSavingsJar(jarId)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
        val emptyId = repo.createSavingsJar("Пустая", "", 10_000_00L, 0L, null, emptyList())
        repo.deleteSavingsJar(emptyId)
        assertNull(db.dao().getSavingsJar(emptyId))

        // Old backups without savings fields (version 1) still import.
        val legacy = backup
            .replace("\"version\": 2", "\"version\": 1")
            .replace(Regex("\"savingsJars\": \\[.*?],\\n    \"savingsGoals\": \\[.*?],\\n", setOf(RegexOption.DOT_MATCHES_ALL)), "")
        assertFalse(legacy.contains("savingsJars"))
        repo.importBackupJson(legacy)
        assertTrue(repo.savingsJars.first().isEmpty())
        assertTrue(repo.savingsGoals.first().isEmpty())
        assertEquals(1, repo.operations.first().count { it.kind == OpKind.SAVINGS_IN && it.savingsJarId == jarId })
    }
}
