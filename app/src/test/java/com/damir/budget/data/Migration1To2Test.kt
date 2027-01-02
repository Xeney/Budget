package com.damir.budget.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Migration1To2Test {
    private val v1Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `isSystem` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_type_name` ON `categories` (`type`, `name`)",
        "CREATE TABLE IF NOT EXISTS `operations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL, `freeDelta` INTEGER NOT NULL, `reserveDelta` INTEGER NOT NULL, `incomeAmount` INTEGER NOT NULL, `expenseAmount` INTEGER NOT NULL, `categoryId` INTEGER, `fundId` INTEGER, `payoutRuleId` INTEGER, `payoutDueDate` INTEGER, `creditId` INTEGER, `creditPaymentId` INTEGER, `personDebtId` INTEGER, `personDebtPaymentId` INTEGER, `salaryMonthKey` TEXT, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_operations_date` ON `operations` (`date`)",
        "CREATE INDEX IF NOT EXISTS `index_operations_categoryId` ON `operations` (`categoryId`)",
        "CREATE INDEX IF NOT EXISTS `index_operations_fundId` ON `operations` (`fundId`)",
        "CREATE INDEX IF NOT EXISTS `index_operations_creditId` ON `operations` (`creditId`)",
        "CREATE INDEX IF NOT EXISTS `index_operations_personDebtId` ON `operations` (`personDebtId`)",
        "CREATE INDEX IF NOT EXISTS `index_operations_salaryMonthKey` ON `operations` (`salaryMonthKey`)",
        "CREATE INDEX IF NOT EXISTS `index_operations_payoutRuleId` ON `operations` (`payoutRuleId`)",
        "CREATE TABLE IF NOT EXISTS `funds` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `note` TEXT NOT NULL, `balance` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `payout_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fundId` INTEGER NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL, `firstDueDate` INTEGER NOT NULL, `recurrence` TEXT NOT NULL, `categoryId` INTEGER, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_payout_rules_fundId` ON `payout_rules` (`fundId`)",
        "CREATE TABLE IF NOT EXISTS `credits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `initialPrincipal` INTEGER NOT NULL, `balance` INTEGER NOT NULL, `annualRateBp` INTEGER NOT NULL, `mandatoryPayment` INTEGER NOT NULL, `plannedExtra` INTEGER NOT NULL, `anchorDate` INTEGER NOT NULL, `paidPeriods` INTEGER NOT NULL, `targetPeriods` INTEGER NOT NULL, `reserved` INTEGER NOT NULL, `closed` INTEGER NOT NULL, `closedDate` INTEGER, `lastTermsChangeAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `credit_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `creditId` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `paidDate` INTEGER NOT NULL, `mandatoryPaid` INTEGER NOT NULL, `interest` INTEGER NOT NULL, `earlyPaid` INTEGER NOT NULL, `principalPaid` INTEGER NOT NULL, `totalPaid` INTEGER NOT NULL, `balanceBefore` INTEGER NOT NULL, `balanceAfter` INTEGER NOT NULL, `plannedExtraBefore` INTEGER NOT NULL, `plannedExtraAfter` INTEGER NOT NULL, `targetPeriodsBefore` INTEGER NOT NULL, `targetPeriodsAfter` INTEGER NOT NULL, `paidPeriodsBefore` INTEGER NOT NULL, `reserveUsed` INTEGER NOT NULL, `freePaid` INTEGER NOT NULL, `operationId` INTEGER NOT NULL, `targetShifted` INTEGER NOT NULL, `closed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_credit_payments_creditId` ON `credit_payments` (`creditId`)",
        "CREATE TABLE IF NOT EXISTS `person_debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `personName` TEXT NOT NULL, `direction` TEXT NOT NULL, `note` TEXT NOT NULL, `initialPrincipal` INTEGER NOT NULL, `principalBalance` INTEGER NOT NULL, `annualRateBp` INTEGER NOT NULL, `mode` TEXT NOT NULL, `startDate` INTEGER NOT NULL, `nextPaymentDate` INTEGER NOT NULL, `endDate` INTEGER NOT NULL, `paymentDay` INTEGER NOT NULL, `reserved` INTEGER NOT NULL, `closed` INTEGER NOT NULL, `closedDate` INTEGER, `lastTermsChangeAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `person_debt_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `personDebtId` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `paidDate` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `interestPart` INTEGER NOT NULL, `principalPart` INTEGER NOT NULL, `principalBefore` INTEGER NOT NULL, `principalAfter` INTEGER NOT NULL, `nextDateBefore` INTEGER NOT NULL, `nextDateAfter` INTEGER NOT NULL, `periodsBefore` INTEGER NOT NULL, `reserveUsed` INTEGER NOT NULL, `operationId` INTEGER NOT NULL, `wasOverdue` INTEGER NOT NULL, `closed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_person_debt_payments_personDebtId` ON `person_debt_payments` (`personDebtId`)",
        "CREATE TABLE IF NOT EXISTS `salary_schedule` (`id` INTEGER NOT NULL, `expectedAmount` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `salary_skips` (`monthKey` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`monthKey`))"
    )

    @Test
    fun `version 1 database migrates to version 2 keeping old data`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-v1-v2-${System.nanoTime()}.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Schema.forEach { raw.execSQL(it) }
        raw.execSQL("INSERT INTO categories(id, name, type, isSystem) VALUES(1, 'Продукты', 'EXPENSE', 1)")
        raw.execSQL(
            "INSERT INTO operations(date, kind, title, amount, freeDelta, reserveDelta, incomeAmount, expenseAmount, note, createdAt) VALUES(?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any>(
                LocalDate.of(2026, 1, 1).toEpochDay(), "INCOME", "Старый доход", 100_000_00L,
                100_000_00L, 0L, 100_000_00L, 0L, "старая операция", 1L
            )
        )
        raw.execSQL("INSERT INTO funds(name, note, balance, createdAt) VALUES('Старый фонд', '', 5000, 1)")
        raw.version = 1
        raw.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .addCallback(AppDatabase.SeedCallback())
            .allowMainThreadQueries()
            .build()
        try {
            val oldOp = db.dao().getOperations().single()
            assertEquals("старая операция", oldOp.note)
            assertEquals(100_000_00L, oldOp.freeDelta)
            assertNull(oldOp.savingsJarId)
            assertEquals("Старый фонд", db.dao().getFunds().single().name)

            // New tables work through the repository after migration.
            val repo = BudgetRepository(db)
            val jarId = repo.createSavingsJar(
                "Новая копилка", "", 50_000_00L, 10_000_00L, null,
                listOf(SavingsGoalDraft("Цель", 25_000_00L))
            )
            repo.depositToSavingsJar(jarId, 10_000_00L, LocalDate.of(2026, 1, 2), "после миграции")
            assertEquals(10_000_00L, db.dao().getSavingsJar(jarId)!!.balance)
            assertEquals(90_000_00L, db.dao().getFreeBalance())
            assertEquals(2, db.dao().getOperations().size) // old income + new jar deposit
            assertEquals(1, db.dao().getOperationsBySavingsJar(jarId).size)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
