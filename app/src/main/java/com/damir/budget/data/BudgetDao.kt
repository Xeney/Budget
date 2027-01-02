package com.damir.budget.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface BudgetDao {
    // ---------- Categories ----------
    @Query("SELECT * FROM categories ORDER BY id")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id")
    suspend fun getCategories(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getCategory(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE type = :type AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findCategory(type: CategoryType, name: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryIgnore(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Query("SELECT COUNT(*) FROM operations WHERE categoryId = :id")
    suspend fun countOperationsByCategory(id: Long): Int

    @Query("SELECT COUNT(*) FROM payout_rules WHERE categoryId = :id")
    suspend fun countPayoutRulesByCategory(id: Long): Int

    // ---------- Operations ----------
    @Query("SELECT * FROM operations ORDER BY date DESC, id DESC")
    fun observeOperations(): Flow<List<OperationEntity>>

    @Query("SELECT * FROM operations ORDER BY date DESC, id DESC")
    suspend fun getOperations(): List<OperationEntity>

    @Query("SELECT * FROM operations WHERE id = :id")
    suspend fun getOperation(id: Long): OperationEntity?

    @Query("SELECT COALESCE(SUM(freeDelta), 0) FROM operations")
    suspend fun getFreeBalance(): Long

    @Query("SELECT COALESCE(SUM(freeDelta), 0) FROM operations")
    fun observeFreeBalance(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOperation(operation: OperationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOperations(operations: List<OperationEntity>)

    @Update
    suspend fun updateOperation(operation: OperationEntity)

    @Delete
    suspend fun deleteOperation(operation: OperationEntity)

    @Query("DELETE FROM operations WHERE id = :id")
    suspend fun deleteOperationById(id: Long)

    @Query("DELETE FROM operations WHERE creditId = :creditId")
    suspend fun deleteOperationsByCredit(creditId: Long)

    @Query("DELETE FROM operations WHERE personDebtId = :debtId")
    suspend fun deleteOperationsByPersonDebt(debtId: Long)

    @Query("SELECT * FROM operations WHERE fundId = :fundId ORDER BY date DESC, id DESC")
    suspend fun getOperationsByFund(fundId: Long): List<OperationEntity>

    @Query("SELECT * FROM operations WHERE creditId = :creditId ORDER BY date DESC, id DESC")
    suspend fun getOperationsByCredit(creditId: Long): List<OperationEntity>

    @Query("SELECT * FROM operations WHERE personDebtId = :debtId ORDER BY date DESC, id DESC")
    suspend fun getOperationsByPersonDebt(debtId: Long): List<OperationEntity>

    @Query("SELECT * FROM operations WHERE savingsJarId = :jarId ORDER BY date DESC, id DESC")
    suspend fun getOperationsBySavingsJar(jarId: Long): List<OperationEntity>

    @Query("SELECT payoutDueDate FROM operations WHERE kind = 'FUND_PAYOUT' AND payoutRuleId = :ruleId AND payoutDueDate IS NOT NULL")
    suspend fun getPaidPayoutDates(ruleId: Long): List<LocalDate>

    @Query("SELECT DISTINCT salaryMonthKey FROM operations WHERE salaryMonthKey IS NOT NULL AND kind = 'INCOME'")
    suspend fun getSalaryMonthKeys(): List<String>

    @Query("SELECT COUNT(*) FROM operations WHERE salaryMonthKey = :monthKey AND kind = 'INCOME'")
    suspend fun countSalaryOperations(monthKey: String): Int

    @Query("SELECT * FROM operations WHERE salaryMonthKey = :monthKey AND kind = 'INCOME' LIMIT 1")
    suspend fun getSalaryOperation(monthKey: String): OperationEntity?

    // ---------- Funds & payout rules ----------
    @Query("SELECT * FROM funds ORDER BY id")
    fun observeFunds(): Flow<List<FundEntity>>

    @Query("SELECT * FROM funds ORDER BY id")
    suspend fun getFunds(): List<FundEntity>

    @Query("SELECT * FROM funds WHERE id = :id")
    suspend fun getFund(id: Long): FundEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFund(fund: FundEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFunds(funds: List<FundEntity>)

    @Update
    suspend fun updateFund(fund: FundEntity)

    @Delete
    suspend fun deleteFund(fund: FundEntity)

    @Query("SELECT * FROM payout_rules ORDER BY id")
    fun observePayoutRules(): Flow<List<PayoutRuleEntity>>

    @Query("SELECT * FROM payout_rules ORDER BY id")
    suspend fun getPayoutRules(): List<PayoutRuleEntity>

    @Query("SELECT * FROM payout_rules WHERE fundId = :fundId ORDER BY id")
    suspend fun getRulesForFund(fundId: Long): List<PayoutRuleEntity>

    @Query("SELECT * FROM payout_rules WHERE id = :id")
    suspend fun getPayoutRule(id: Long): PayoutRuleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayoutRule(rule: PayoutRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayoutRules(rules: List<PayoutRuleEntity>)

    @Update
    suspend fun updatePayoutRule(rule: PayoutRuleEntity)

    @Delete
    suspend fun deletePayoutRule(rule: PayoutRuleEntity)

    @Query("DELETE FROM payout_rules WHERE id = :id")
    suspend fun deletePayoutRuleById(id: Long)

    // ---------- Savings jars & goals ----------
    @Query("SELECT * FROM savings_jars ORDER BY archived ASC, id DESC")
    fun observeSavingsJars(): Flow<List<SavingsJarEntity>>

    @Query("SELECT * FROM savings_jars ORDER BY archived ASC, id DESC")
    suspend fun getSavingsJars(): List<SavingsJarEntity>

    @Query("SELECT * FROM savings_jars WHERE id = :id")
    suspend fun getSavingsJar(id: Long): SavingsJarEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSavingsJar(jar: SavingsJarEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavingsJars(jars: List<SavingsJarEntity>)

    @Update
    suspend fun updateSavingsJar(jar: SavingsJarEntity)

    @Delete
    suspend fun deleteSavingsJar(jar: SavingsJarEntity)

    @Query("SELECT * FROM savings_goals ORDER BY jarId, orderIndex, id")
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY jarId, orderIndex, id")
    suspend fun getSavingsGoals(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE jarId = :jarId ORDER BY orderIndex, id")
    suspend fun getGoalsForJar(jarId: Long): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSavingsGoal(goal: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavingsGoals(goals: List<SavingsGoalEntity>)

    @Query("DELETE FROM savings_goals WHERE jarId = :jarId")
    suspend fun deleteGoalsForJar(jarId: Long)

    // ---------- Credits ----------
    @Query("SELECT * FROM credits ORDER BY closed ASC, id DESC")
    fun observeCredits(): Flow<List<CreditEntity>>

    @Query("SELECT * FROM credits ORDER BY closed ASC, id DESC")
    suspend fun getCredits(): List<CreditEntity>

    @Query("SELECT * FROM credits WHERE id = :id")
    suspend fun getCredit(id: Long): CreditEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCredit(credit: CreditEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredits(credits: List<CreditEntity>)

    @Update
    suspend fun updateCredit(credit: CreditEntity)

    @Delete
    suspend fun deleteCredit(credit: CreditEntity)

    @Query("SELECT * FROM credit_payments ORDER BY id DESC")
    fun observeCreditPayments(): Flow<List<CreditPaymentEntity>>

    @Query("SELECT * FROM credit_payments WHERE creditId = :creditId ORDER BY id DESC")
    suspend fun getCreditPayments(creditId: Long): List<CreditPaymentEntity>

    @Query("SELECT * FROM credit_payments WHERE creditId = :creditId ORDER BY id DESC LIMIT 1")
    suspend fun getLastCreditPayment(creditId: Long): CreditPaymentEntity?

    @Query("SELECT * FROM credit_payments ORDER BY id")
    suspend fun getAllCreditPayments(): List<CreditPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCreditPayment(payment: CreditPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreditPayments(payments: List<CreditPaymentEntity>)

    @Query("DELETE FROM credit_payments WHERE id = :id")
    suspend fun deleteCreditPaymentById(id: Long)

    @Query("UPDATE credits SET initialPrincipal = balance + COALESCE((SELECT SUM(principalPaid) FROM credit_payments WHERE creditId = credits.id), 0)")
    suspend fun repairCreditProgressBases()

    // ---------- Person debts ----------
    @Query("SELECT * FROM person_debts ORDER BY closed ASC, id DESC")
    fun observePersonDebts(): Flow<List<PersonDebtEntity>>

    @Query("SELECT * FROM person_debts ORDER BY closed ASC, id DESC")
    suspend fun getPersonDebts(): List<PersonDebtEntity>

    @Query("SELECT * FROM person_debts WHERE id = :id")
    suspend fun getPersonDebt(id: Long): PersonDebtEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPersonDebt(debt: PersonDebtEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonDebts(debts: List<PersonDebtEntity>)

    @Update
    suspend fun updatePersonDebt(debt: PersonDebtEntity)

    @Delete
    suspend fun deletePersonDebt(debt: PersonDebtEntity)

    @Query("SELECT * FROM person_debt_payments ORDER BY id DESC")
    fun observePersonDebtPayments(): Flow<List<PersonDebtPaymentEntity>>

    @Query("SELECT * FROM person_debt_payments WHERE personDebtId = :debtId ORDER BY id DESC")
    suspend fun getPersonDebtPayments(debtId: Long): List<PersonDebtPaymentEntity>

    @Query("SELECT * FROM person_debt_payments WHERE personDebtId = :debtId ORDER BY id DESC LIMIT 1")
    suspend fun getLastPersonDebtPayment(debtId: Long): PersonDebtPaymentEntity?

    @Query("SELECT * FROM person_debt_payments ORDER BY id")
    suspend fun getAllPersonDebtPayments(): List<PersonDebtPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPersonDebtPayment(payment: PersonDebtPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonDebtPayments(payments: List<PersonDebtPaymentEntity>)

    @Query("DELETE FROM person_debt_payments WHERE id = :id")
    suspend fun deletePersonDebtPaymentById(id: Long)

    @Query("UPDATE person_debts SET initialPrincipal = principalBalance + COALESCE((SELECT SUM(principalPart) FROM person_debt_payments WHERE personDebtId = person_debts.id), 0)")
    suspend fun repairPersonDebtProgressBases()

    // ---------- Salary ----------
    @Query("SELECT * FROM salary_schedule WHERE id = 1")
    fun observeSalarySchedule(): Flow<SalaryScheduleEntity?>

    @Query("SELECT * FROM salary_schedule WHERE id = 1")
    suspend fun getSalarySchedule(): SalaryScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalarySchedule(schedule: SalaryScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalarySchedules(schedules: List<SalaryScheduleEntity>)

    @Query("SELECT * FROM salary_skips")
    fun observeSalarySkips(): Flow<List<SalarySkipEntity>>

    @Query("SELECT * FROM salary_skips")
    suspend fun getSalarySkips(): List<SalarySkipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalarySkip(skip: SalarySkipEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalarySkips(skips: List<SalarySkipEntity>)

    @Query("DELETE FROM salary_skips WHERE monthKey = :monthKey")
    suspend fun deleteSalarySkip(monthKey: String)

    // ---------- Backup ----------
    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("DELETE FROM operations")
    suspend fun clearOperations()

    @Query("DELETE FROM funds")
    suspend fun clearFunds()

    @Query("DELETE FROM savings_goals")
    suspend fun clearSavingsGoals()

    @Query("DELETE FROM savings_jars")
    suspend fun clearSavingsJars()

    @Query("DELETE FROM payout_rules")
    suspend fun clearPayoutRules()

    @Query("DELETE FROM credits")
    suspend fun clearCredits()

    @Query("DELETE FROM credit_payments")
    suspend fun clearCreditPayments()

    @Query("DELETE FROM person_debts")
    suspend fun clearPersonDebts()

    @Query("DELETE FROM person_debt_payments")
    suspend fun clearPersonDebtPayments()

    @Query("DELETE FROM salary_schedule")
    suspend fun clearSalarySchedule()

    @Query("DELETE FROM salary_skips")
    suspend fun clearSalarySkips()
}
