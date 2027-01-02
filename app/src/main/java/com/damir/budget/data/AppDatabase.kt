package com.damir.budget.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        OperationEntity::class,
        FundEntity::class,
        SavingsJarEntity::class,
        SavingsGoalEntity::class,
        PayoutRuleEntity::class,
        CreditEntity::class,
        CreditPaymentEntity::class,
        PersonDebtEntity::class,
        PersonDebtPaymentEntity::class,
        SalaryScheduleEntity::class,
        SalarySkipEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): BudgetDao

    companion object {
        const val CATEGORY_CREDITS = 7L
        const val CATEGORY_PERSON_DEBT = 8L
        const val CATEGORY_OTHER_EXPENSE = 10L
        const val CATEGORY_SALARY = 11L
        const val CATEGORY_DEBT_INTEREST = 12L

        val DEFAULT_CATEGORIES: List<CategoryEntity> = listOf(
            CategoryEntity(1, "Продукты", CategoryType.EXPENSE, true),
            CategoryEntity(2, "Жильё", CategoryType.EXPENSE, true),
            CategoryEntity(3, "Транспорт", CategoryType.EXPENSE, true),
            CategoryEntity(4, "Связь", CategoryType.EXPENSE, true),
            CategoryEntity(5, "Здоровье", CategoryType.EXPENSE, true),
            CategoryEntity(6, "Обучение", CategoryType.EXPENSE, true),
            CategoryEntity(7, "Кредиты", CategoryType.EXPENSE, true),
            CategoryEntity(8, "Долги", CategoryType.EXPENSE, true),
            CategoryEntity(9, "Развлечения", CategoryType.EXPENSE, true),
            CategoryEntity(10, "Прочее", CategoryType.EXPENSE, true),
            CategoryEntity(11, "Зарплата", CategoryType.INCOME, true),
            CategoryEntity(12, "Проценты по долгам", CategoryType.INCOME, true),
            CategoryEntity(13, "Прочие доходы", CategoryType.INCOME, true)
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null
        @Volatile
        private var INSTANCE_CONTEXT: Context? = null

        fun get(context: Context): AppDatabase {
            val appContext = context.applicationContext
            val current = INSTANCE
            if (current != null && INSTANCE_CONTEXT === appContext) return current
            return synchronized(this) {
                val existing = INSTANCE
                if (existing != null && INSTANCE_CONTEXT === appContext) {
                    existing
                } else {
                    Room.databaseBuilder(
                        appContext,
                        AppDatabase::class.java,
                        "budget.db"
                    )
                        .addMigrations(MIGRATION_1_2)
                        .addCallback(SeedCallback())
                        .build()
                        .also {
                            INSTANCE = it
                            INSTANCE_CONTEXT = appContext
                        }
                }
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `savings_jars` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`targetAmount` INTEGER NOT NULL, " +
                        "`monthlyAmount` INTEGER NOT NULL, " +
                        "`targetDate` INTEGER, " +
                        "`balance` INTEGER NOT NULL, " +
                        "`archived` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`archivedAt` INTEGER)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `savings_goals` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`jarId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`amount` INTEGER NOT NULL, " +
                        "`orderIndex` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_jarId` ON `savings_goals` (`jarId`)")
                db.execSQL("ALTER TABLE `operations` ADD COLUMN `savingsJarId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operations_savingsJarId` ON `operations` (`savingsJarId`)")
            }
        }
    }

    class SeedCallback : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            DEFAULT_CATEGORIES.forEach { c ->
                db.execSQL(
                    "INSERT OR IGNORE INTO categories (id, name, type, isSystem) VALUES (?, ?, ?, ?)",
                    arrayOf(c.id, c.name, c.type.name, if (c.isSystem) 1 else 0)
                )
            }
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            // Progress bases must always equal "current balance + actually repaid principal".
            // This idempotent repair also fixes databases created by 1.0.x/1.1.0 where a manual
            // balance edit was wrongly counted as repayment progress.
            db.execSQL(
                "UPDATE credits SET initialPrincipal = balance + COALESCE(" +
                    "(SELECT SUM(principalPaid) FROM credit_payments WHERE creditId = credits.id), 0)"
            )
            db.execSQL(
                "UPDATE person_debts SET initialPrincipal = principalBalance + COALESCE(" +
                    "(SELECT SUM(principalPart) FROM person_debt_payments WHERE personDebtId = person_debts.id), 0)"
            )
        }
    }
}
