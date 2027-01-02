package com.damir.budget.domain

import com.damir.budget.data.CreditEntity
import com.damir.budget.data.FundEntity
import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.PayoutRuleEntity
import com.damir.budget.data.PersonDebtEntity
import com.damir.budget.data.SalaryScheduleEntity
import com.damir.budget.data.SalarySkipEntity
import com.damir.budget.data.SavingsJarEntity
import java.time.LocalDate
import java.time.YearMonth

enum class PlanNeedKind { FUND, SAVINGS_JAR, CREDIT, PERSON_DEBT }

data class PlanNeed(
    val key: String,
    val kind: PlanNeedKind,
    val refId: Long,
    val title: String,
    val subtitle: String,
    val amount: Long,
    val dueDate: LocalDate?
)

fun PayoutRuleEntity.toSpec(): PayoutSpec = PayoutSpec(
    id = id,
    fundId = fundId,
    title = title,
    amount = amount,
    firstDueDate = firstDueDate,
    recurrence = recurrence,
    categoryId = categoryId
)

fun SalaryScheduleEntity.toDomain(): SalarySchedule = SalarySchedule(
    expectedAmount = expectedAmount,
    dayOfMonth = dayOfMonth,
    enabled = enabled
)

fun paidPayoutDatesByRule(operations: List<OperationEntity>): Map<Long, Set<LocalDate>> {
    val result = HashMap<Long, MutableSet<LocalDate>>()
    operations.forEach { op ->
        if (op.kind == OpKind.FUND_PAYOUT && op.payoutRuleId != null && op.payoutDueDate != null) {
            result.getOrPut(op.payoutRuleId) { HashSet() }.add(op.payoutDueDate)
        }
    }
    return result
}

fun confirmedSalaryMonthKeys(operations: List<OperationEntity>): Set<String> =
    operations.filter { it.kind == OpKind.INCOME && it.salaryMonthKey != null }
        .mapNotNull { it.salaryMonthKey }
        .toSet()

fun pendingSalaryForMonth(
    schedule: SalaryScheduleEntity?,
    operations: List<OperationEntity>,
    skips: List<SalarySkipEntity>,
    today: LocalDate
): Boolean {
    if (schedule == null) return false
    return SalaryEngine.isPending(
        schedule = schedule.toDomain(),
        today = today,
        confirmedMonthKeys = confirmedSalaryMonthKeys(operations),
        skippedMonthKeys = skips.map { it.monthKey }.toSet()
    )
}

object OverviewEngine {
    /**
     * What should be reserved or paid this month:
     *  - monthly contribution to funds with scheduled payouts;
     *  - monthly contribution to savings jars that have both a target and a monthly amount;
     *  - next credit payment if it is due this month (or overdue);
     *  - next payment on personal debts I owe if it is due this month (or overdue).
     * Already reserved/deposited amounts are subtracted. Items with zero remaining need are omitted.
     */
    fun planNeeds(
        today: LocalDate,
        funds: List<FundEntity>,
        rules: List<PayoutRuleEntity>,
        operations: List<OperationEntity>,
        credits: List<CreditEntity>,
        personDebts: List<PersonDebtEntity>,
        savingsJars: List<SavingsJarEntity> = emptyList()
    ): List<PlanNeed> {
        val result = ArrayList<PlanNeed>()
        val endOfMonth = YearMonth.from(today).atEndOfMonth()
        val paidByRule = paidPayoutDatesByRule(operations)

        funds.forEach { fund ->
            val fundRules = rules.filter { it.fundId == fund.id }
            if (fundRules.isNotEmpty()) {
                val occurrences = FundEngine.upcoming(fundRules.map { it.toSpec() }, paidByRule)
                val plan = FundEngine.plan(fund.balance, occurrences, today)
                val nearest = plan.nearest
                if (nearest != null && plan.monthlyNeed > 0L) {
                    val overdue = if (plan.isOverdue) " · просрочено" else ""
                    result += PlanNeed(
                        key = "fund:${fund.id}",
                        kind = PlanNeedKind.FUND,
                        refId = fund.id,
                        title = fund.name,
                        subtitle = "на «${nearest.rule.title}» до ${Dates.formatShort(nearest.dueDate)}$overdue · ${plan.monthsLeft} мес.",
                        amount = plan.monthlyNeed,
                        dueDate = nearest.dueDate
                    )
                }
            }
        }

        savingsJars.filter { !it.archived && it.targetAmount > 0L && it.monthlyAmount > 0L }.forEach { jar ->
            val remainingToTarget = (jar.targetAmount - jar.balance).coerceAtLeast(0L)
            if (remainingToTarget > 0L) {
                val plan = SavingsEngine.plan(jar, emptyList(), operations, today)
                val need = minOf(plan.monthlyRemaining, remainingToTarget)
                if (need > 0L) {
                    result += PlanNeed(
                        key = "jar:${jar.id}",
                        kind = PlanNeedKind.SAVINGS_JAR,
                        refId = jar.id,
                        title = "Копилка «${jar.name}»",
                        subtitle = "ежемесячный взнос · до цели ${Money.format(remainingToTarget)}",
                        amount = need,
                        dueDate = null
                    )
                }
            }
        }

        credits.filter { !it.closed }.forEach { credit ->
            val defaults = CreditEngine.paymentDefaults(credit.toPlanState())
            val due = defaults.dueDate
            if (!due.isAfter(endOfMonth)) {
                val need = (defaults.plannedTotal - credit.reserved).coerceAtLeast(0L)
                if (need > 0L) {
                    val overdue = if (due.isBefore(today)) " · просрочено" else ""
                    result += PlanNeed(
                        key = "credit:${credit.id}",
                        kind = PlanNeedKind.CREDIT,
                        refId = credit.id,
                        title = "Кредит «${credit.name}»",
                        subtitle = "платёж до ${Dates.formatShort(due)}$overdue (обязательный + досрочный)",
                        amount = need,
                        dueDate = due
                    )
                }
            }
        }

        personDebts.filter { !it.closed && it.direction == DebtDirection.OWED_BY_ME }.forEach { debt ->
            val projection = PersonDebtEngine.projection(debt.toState(), today)
            val due = projection.nextDueDate
            if (due != null && !due.isAfter(endOfMonth)) {
                val need = (projection.scheduledPayment - debt.reserved).coerceAtLeast(0L)
                if (need > 0L) {
                    val overdue = if (due.isBefore(today)) " · просрочено" else ""
                    result += PlanNeed(
                        key = "person:${debt.id}",
                        kind = PlanNeedKind.PERSON_DEBT,
                        refId = debt.id,
                        title = "Долг: ${debt.personName}",
                        subtitle = "платёж до ${Dates.formatShort(due)}$overdue",
                        amount = need,
                        dueDate = due
                    )
                }
            }
        }
        return result.sortedWith(compareBy<PlanNeed> { it.dueDate ?: LocalDate.MAX })
    }
}
