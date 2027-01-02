package com.damir.budget.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.damir.budget.domain.CreditPlanState
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.PersonDebtState
import com.damir.budget.domain.Recurrence
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
enum class CategoryType { EXPENSE, INCOME }

@Serializable
enum class OpKind {
    INCOME,
    EXPENSE,
    RESERVE_IN,
    RESERVE_OUT,
    FUND_PAYOUT,
    CREDIT_PAYMENT,
    PERSON_DEBT_PAYMENT,
    PERSON_DEBT_COLLECTION,
    LOAN_RECEIVED,
    LOAN_ISSUED,
    ADJUSTMENT,
    SAVINGS_IN,
    SAVINGS_OUT,
    SAVINGS_PAYOUT
}

@Serializable
@Entity(tableName = "categories", indices = [Index(value = ["type", "name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: CategoryType,
    val isSystem: Boolean = false
)

@Serializable
@Entity(
    tableName = "operations",
    indices = [
        Index("date"), Index("categoryId"), Index("fundId"), Index("creditId"),
        Index("personDebtId"), Index("salaryMonthKey"), Index("payoutRuleId"),
        Index("savingsJarId")
    ]
)
data class OperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Serializable(with = LocalDateIsoSerializer::class) val date: LocalDate,
    val kind: OpKind,
    val title: String,
    val amount: Long,
    val freeDelta: Long,
    val reserveDelta: Long = 0,
    val incomeAmount: Long = 0,
    val expenseAmount: Long = 0,
    val categoryId: Long? = null,
    val fundId: Long? = null,
    val payoutRuleId: Long? = null,
    @Serializable(with = LocalDateIsoSerializer::class) val payoutDueDate: LocalDate? = null,
    val creditId: Long? = null,
    val creditPaymentId: Long? = null,
    val personDebtId: Long? = null,
    val personDebtPaymentId: Long? = null,
    val salaryMonthKey: String? = null,
    val note: String = "",
    val createdAt: Long = 0,
    val savingsJarId: Long? = null
)

@Serializable
@Entity(tableName = "funds")
data class FundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val balance: Long = 0,
    val createdAt: Long = 0
)

@Serializable
@Entity(tableName = "savings_jars")
data class SavingsJarEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val targetAmount: Long,
    val monthlyAmount: Long = 0,
    @Serializable(with = LocalDateIsoSerializer::class) val targetDate: LocalDate? = null,
    val balance: Long = 0,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val archivedAt: Long? = null
)

@Serializable
@Entity(tableName = "savings_goals", indices = [Index("jarId")])
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jarId: Long,
    val name: String,
    val amount: Long,
    val orderIndex: Int = 0,
    val createdAt: Long = 0
)

@Serializable
@Entity(tableName = "payout_rules", indices = [Index("fundId")])
data class PayoutRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fundId: Long,
    val title: String,
    val amount: Long,
    @Serializable(with = LocalDateIsoSerializer::class) val firstDueDate: LocalDate,
    val recurrence: Recurrence,
    val categoryId: Long? = null,
    val createdAt: Long = 0
)

@Serializable
@Entity(tableName = "credits")
data class CreditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val initialPrincipal: Long,
    val balance: Long,
    val annualRateBp: Long,
    val mandatoryPayment: Long,
    val plannedExtra: Long,
    @Serializable(with = LocalDateIsoSerializer::class) val anchorDate: LocalDate,
    val paidPeriods: Int,
    val targetPeriods: Int,
    val reserved: Long = 0,
    val closed: Boolean = false,
    @Serializable(with = LocalDateIsoSerializer::class) val closedDate: LocalDate? = null,
    /** Timestamp of the last manual change of terms (not payments/reserves). */
    val lastTermsChangeAt: Long = 0,
    val createdAt: Long = 0
) {
    fun toPlanState(): CreditPlanState = CreditPlanState(
        balance = balance,
        annualRateBp = annualRateBp,
        mandatoryPayment = mandatoryPayment,
        plannedExtra = plannedExtra,
        anchorDate = anchorDate,
        paidPeriods = paidPeriods,
        targetPeriods = targetPeriods
    )
}

@Serializable
@Entity(tableName = "credit_payments", indices = [Index("creditId")])
data class CreditPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val creditId: Long,
    @Serializable(with = LocalDateIsoSerializer::class) val dueDate: LocalDate,
    @Serializable(with = LocalDateIsoSerializer::class) val paidDate: LocalDate,
    val mandatoryPaid: Long,
    val interest: Long,
    val earlyPaid: Long,
    val principalPaid: Long,
    val totalPaid: Long,
    val balanceBefore: Long,
    val balanceAfter: Long,
    val plannedExtraBefore: Long,
    val plannedExtraAfter: Long,
    val targetPeriodsBefore: Int,
    val targetPeriodsAfter: Int,
    val paidPeriodsBefore: Int,
    val reserveUsed: Long = 0,
    val freePaid: Long = 0,
    val operationId: Long = 0,
    val targetShifted: Boolean = false,
    val closed: Boolean = false,
    val createdAt: Long = 0
)

@Serializable
@Entity(tableName = "person_debts")
data class PersonDebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personName: String,
    val direction: DebtDirection,
    val note: String = "",
    val initialPrincipal: Long,
    val principalBalance: Long,
    val annualRateBp: Long,
    val mode: PersonDebtMode,
    @Serializable(with = LocalDateIsoSerializer::class) val startDate: LocalDate,
    @Serializable(with = LocalDateIsoSerializer::class) val nextPaymentDate: LocalDate,
    @Serializable(with = LocalDateIsoSerializer::class) val endDate: LocalDate,
    val paymentDay: Int,
    val reserved: Long = 0,
    val closed: Boolean = false,
    @Serializable(with = LocalDateIsoSerializer::class) val closedDate: LocalDate? = null,
    val lastTermsChangeAt: Long = 0,
    val createdAt: Long = 0
) {
    fun toState(): PersonDebtState = PersonDebtState(
        principal = principalBalance,
        annualRateBp = annualRateBp,
        mode = mode,
        nextPaymentDate = nextPaymentDate,
        endDate = endDate,
        startDate = startDate,
        paymentDay = paymentDay
    )
}

@Serializable
@Entity(tableName = "person_debt_payments", indices = [Index("personDebtId")])
data class PersonDebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personDebtId: Long,
    @Serializable(with = LocalDateIsoSerializer::class) val dueDate: LocalDate,
    @Serializable(with = LocalDateIsoSerializer::class) val paidDate: LocalDate,
    val amount: Long,
    val interestPart: Long,
    val principalPart: Long,
    val principalBefore: Long,
    val principalAfter: Long,
    @Serializable(with = LocalDateIsoSerializer::class) val nextDateBefore: LocalDate,
    @Serializable(with = LocalDateIsoSerializer::class) val nextDateAfter: LocalDate,
    val periodsBefore: Int,
    val reserveUsed: Long = 0,
    val operationId: Long = 0,
    val wasOverdue: Boolean = false,
    val closed: Boolean = false,
    val createdAt: Long = 0
)

@Serializable
@Entity(tableName = "salary_schedule")
data class SalaryScheduleEntity(
    @PrimaryKey val id: Int = 1,
    val expectedAmount: Long,
    val dayOfMonth: Int,
    val enabled: Boolean = true,
    val createdAt: Long = 0
)

@Serializable
@Entity(tableName = "salary_skips")
data class SalarySkipEntity(
    @PrimaryKey val monthKey: String,
    val createdAt: Long = 0
)

@Serializable
data class BackupData(
    val version: Int = 2,
    val exportedAt: Long = 0,
    val categories: List<CategoryEntity> = emptyList(),
    val operations: List<OperationEntity> = emptyList(),
    val funds: List<FundEntity> = emptyList(),
    val savingsJars: List<SavingsJarEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val payoutRules: List<PayoutRuleEntity> = emptyList(),
    val credits: List<CreditEntity> = emptyList(),
    val creditPayments: List<CreditPaymentEntity> = emptyList(),
    val personDebts: List<PersonDebtEntity> = emptyList(),
    val personDebtPayments: List<PersonDebtPaymentEntity> = emptyList(),
    val salarySchedule: List<SalaryScheduleEntity> = emptyList(),
    val salarySkips: List<SalarySkipEntity> = emptyList()
)
