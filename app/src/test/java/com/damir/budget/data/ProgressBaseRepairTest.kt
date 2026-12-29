package com.damir.budget.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.PersonDebtMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProgressBaseRepairTest {
    @Test
    fun `opening a legacy database repairs inflated progress bases`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "progress-repair-${System.nanoTime()}.db"
        context.deleteDatabase(dbName)
        fun open(): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addCallback(AppDatabase.SeedCallback())
            .allowMainThreadQueries()
            .build()

        var db = open()
        try {
            val repo = BudgetRepository(db)
            repo.addIncome(LocalDate.of(2026, 1, 1), 200_000_00L, 13)
            val creditId = repo.createCredit(
                name = "Кредит", balance = 100_000_00L, annualRateBp = 0L,
                mandatoryPayment = 10_000_00L, plannedExtra = 0L, nextDueDate = LocalDate.of(2026, 2, 1)
            )
            repo.payCredit(creditId, 0L, LocalDate.of(2026, 2, 1)) // repaid 10 000, balance 90 000

            val debtId = repo.createPersonDebt(
                personName = "Мама", direction = DebtDirection.OWED_BY_ME, note = "",
                principal = 12_500_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
                startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = LocalDate.of(2026, 2, 1),
                endDate = LocalDate.of(2026, 11, 1)
            )
            repo.payPersonDebt(debtId, 3_000_00L, LocalDate.of(2026, 2, 1)) // repaid 3 000, balance 9 500

            // Simulate legacy 1.0.x/1.1.0 state after manual balance edits:
            // initialPrincipal stayed at the old amount while balance was lowered by hand.
            db.openHelper.writableDatabase.execSQL(
                "UPDATE credits SET initialPrincipal = 10000000, balance = 8000000 WHERE id = $creditId"
            )
            db.openHelper.writableDatabase.execSQL(
                "UPDATE person_debts SET initialPrincipal = 1250000, principalBalance = 800000 WHERE id = $debtId"
            )
        } finally {
            db.close()
        }

        // Reopening runs the idempotent repair in SeedCallback.onOpen().
        db = open()
        try {
            val credit = db.dao().getCredit(1L)!!
            assertEquals(80_000_00L, credit.balance)
            assertEquals(90_000_00L, credit.initialPrincipal) // 80 000 + 10 000 actual payments
            assertEquals(10_000_00L, credit.initialPrincipal - credit.balance)

            val debt = db.dao().getPersonDebt(1L)!!
            assertEquals(8_000_00L, debt.principalBalance)
            assertEquals(11_000_00L, debt.initialPrincipal) // 8 000 + 3 000 actual payments
            assertEquals(3_000_00L, debt.initialPrincipal - debt.principalBalance)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `repair fixes an unpaid restated debt to zero percent`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "progress-repair-zero-${System.nanoTime()}.db"
        context.deleteDatabase(dbName)
        fun open(): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addCallback(AppDatabase.SeedCallback())
            .allowMainThreadQueries()
            .build()

        var db = open()
        try {
            val repo = BudgetRepository(db)
            val debtId = repo.createPersonDebt(
                personName = "Мама", direction = DebtDirection.OWED_BY_ME, note = "",
                principal = 10_000_00L, annualRateBp = 0L, mode = PersonDebtMode.ANNUITY,
                startDate = LocalDate.of(2026, 1, 1), nextPaymentDate = LocalDate.of(2026, 2, 1),
                endDate = LocalDate.of(2026, 11, 1)
            )
            // Legacy state: started at 12 500, edited down to 10 000, no payments, initial stayed 12 500.
            db.openHelper.writableDatabase.execSQL(
                "UPDATE person_debts SET initialPrincipal = 1250000 WHERE id = $debtId"
            )
        } finally {
            db.close()
        }

        db = open()
        try {
            val debt = db.dao().getPersonDebt(1L)!!
            assertEquals(10_000_00L, debt.principalBalance)
            assertEquals(10_000_00L, debt.initialPrincipal)
            assertEquals(0L, debt.initialPrincipal - debt.principalBalance)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
