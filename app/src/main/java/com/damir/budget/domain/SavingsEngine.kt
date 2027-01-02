package com.damir.budget.domain

import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.SavingsGoalEntity
import com.damir.budget.data.SavingsJarEntity
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

data class SavingsGoalShare(
    val goalId: Long,
    val name: String,
    val target: Long,
    val saved: Long,
    val remaining: Long,
    val progress: Float
)

data class SavingsJarPlan(
    val balance: Long,
    val target: Long,
    val remaining: Long,
    val progress: Float,
    val overTarget: Long,
    val unallocated: Long,
    val goals: List<SavingsGoalShare>,
    val monthlyAmount: Long,
    val depositedThisMonth: Long,
    val monthlyRemaining: Long,
    val forecastMonths: Int?,
    val forecastDate: LocalDate?,
    val requiredMonthly: Long?,
    val goalDatePassed: Boolean,
    val reached: Boolean,
    val onTrack: Boolean?
)

/**
 * One common savings jar balance. Goals are not separate envelopes: their saved amounts are
 * derived automatically from the jar balance in proportion to their target amounts, so no manual
 * allocation is needed and the distribution cannot be edited.
 */
object SavingsEngine {
    fun depositedThisMonth(
        operations: List<OperationEntity>,
        jarId: Long,
        month: YearMonth
    ): Long = operations
        .filter {
            it.kind == OpKind.SAVINGS_IN && it.savingsJarId == jarId &&
                YearMonth.from(it.date) == month
        }
        .sumOf { it.amount }

    fun plan(
        jar: SavingsJarEntity,
        goals: List<SavingsGoalEntity>,
        operations: List<OperationEntity>,
        today: LocalDate
    ): SavingsJarPlan {
        val orderedGoals = goals.sortedWith(compareBy<SavingsGoalEntity> { it.orderIndex }.thenBy { it.id })
        val deposited = depositedThisMonth(operations, jar.id, YearMonth.from(today))
        val monthlyRemaining = if (jar.monthlyAmount > 0L) {
            (jar.monthlyAmount - deposited).coerceAtLeast(0L)
        } else 0L
        return plan(jar, orderedGoals, deposited, today, monthlyRemaining)
    }

    fun plan(
        jar: SavingsJarEntity,
        goals: List<SavingsGoalEntity>,
        depositedThisMonth: Long,
        today: LocalDate,
        monthlyRemaining: Long = (jar.monthlyAmount - depositedThisMonth).coerceAtLeast(0L)
    ): SavingsJarPlan {
        val orderedGoals = goals.sortedWith(compareBy<SavingsGoalEntity> { it.orderIndex }.thenBy { it.id })
        val target = jar.targetAmount
        val balance = jar.balance
        val remaining = (target - balance).coerceAtLeast(0L)
        val overTarget = (balance - target).coerceAtLeast(0L)
        val progress = if (target > 0L) {
            (balance.toDouble() / target.toDouble()).coerceIn(0.0, 1.0).toFloat()
        } else 0f

        val shares = if (target <= 0L || orderedGoals.isEmpty()) {
            orderedGoals.map {
                SavingsGoalShare(it.id, it.name, it.amount, 0L, it.amount, 0f)
            }
        } else if (balance >= target) {
            orderedGoals.map {
                SavingsGoalShare(it.id, it.name, it.amount, it.amount, 0L, 1f)
            }
        } else {
            proportionalShares(balance, target, orderedGoals)
        }
        val sumGoals = orderedGoals.sumOf { it.amount }
        val goalsTargetCapped = sumGoals.coerceAtMost(target)
        val allocated = shares.sumOf { it.saved }
        val unallocated = if (balance >= target) {
            (target - goalsTargetCapped).coerceAtLeast(0L)
        } else {
            (balance - allocated).coerceAtLeast(0L)
        }

        val forecastMonths: Int? = if (remaining > 0L && jar.monthlyAmount > 0L) {
            val months = ceilDiv(remaining, jar.monthlyAmount)
            if (months > Int.MAX_VALUE) Int.MAX_VALUE else months.toInt()
        } else null
        val forecastDate = forecastMonths?.let { today.plusMonths(it.toLong()) }

        val goalDatePassed = jar.targetDate != null && jar.targetDate.isBefore(today) && remaining > 0L
        val requiredMonthly: Long? = if (jar.targetDate != null && remaining > 0L) {
            val months = Dates.monthsUntil(today, jar.targetDate)
            ceilDiv(remaining, months.toLong())
        } else null
        val onTrack: Boolean? = if (requiredMonthly != null && jar.monthlyAmount > 0L && remaining > 0L) {
            jar.monthlyAmount >= requiredMonthly
        } else null

        return SavingsJarPlan(
            balance = balance,
            target = target,
            remaining = remaining,
            progress = progress,
            overTarget = overTarget,
            unallocated = unallocated,
            goals = shares,
            monthlyAmount = jar.monthlyAmount,
            depositedThisMonth = depositedThisMonth,
            monthlyRemaining = monthlyRemaining,
            forecastMonths = forecastMonths,
            forecastDate = forecastDate,
            requiredMonthly = requiredMonthly,
            goalDatePassed = goalDatePassed,
            reached = target > 0L && balance >= target,
            onTrack = onTrack
        )
    }

    /**
     * Splits [balance] (which is less than [target]) between goals proportionally to their target
     * amounts using the largest-remainder method, so the sum of saved amounts is exact to the kopeck.
     */
    private fun proportionalShares(
        balance: Long,
        target: Long,
        goals: List<SavingsGoalEntity>
    ): List<SavingsGoalShare> {
        val sumGoals = goals.sumOf { it.amount }
        if (sumGoals <= 0L || balance <= 0L) {
            return goals.map { SavingsGoalShare(it.id, it.name, it.amount, 0L, it.amount, 0f) }
        }
        // Goals cannot exceed the overall target; repository validation keeps sum <= target.
        val effectiveSum = sumGoals.coerceAtMost(target)
        val totalForGoals = mulDiv(balance, effectiveSum, target)
        val bases = LongArray(goals.size)
        val remainders = LongArray(goals.size)
        goals.forEachIndexed { index, goal ->
            val scaled = goal.amount.coerceAtMost(target)
            bases[index] = mulDiv(balance, scaled, target).coerceAtMost(goal.amount)
            remainders[index] = mulRem(balance, scaled, target)
        }
        var leftover = totalForGoals - bases.sum()
        if (leftover > 0L) {
            val order = goals.indices.sortedWith(
                compareByDescending<Int> { remainders[it] }.thenBy { goals[it].id }.thenBy { it }
            )
            var guard = 0
            while (leftover > 0L && guard < order.size * 2) {
                var progressed = false
                for (index in order) {
                    if (leftover <= 0L) break
                    if (bases[index] < goals[index].amount && bases[index] < totalForGoals) {
                        bases[index] += 1L
                        leftover -= 1L
                        progressed = true
                    }
                }
                if (!progressed) break
                guard++
            }
        }
        // Safety: never allocate more than the balance.
        var used = 0L
        return goals.mapIndexed { index, goal ->
            val saved = minOf(bases[index].coerceAtLeast(0L), (balance - used).coerceAtLeast(0L))
            used += saved
            val progress = if (goal.amount > 0L) (saved.toDouble() / goal.amount.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f
            SavingsGoalShare(
                goalId = goal.id,
                name = goal.name,
                target = goal.amount,
                saved = saved,
                remaining = (goal.amount - saved).coerceAtLeast(0L),
                progress = progress
            )
        }
    }

    private fun mulDiv(a: Long, b: Long, c: Long): Long =
        BigInteger.valueOf(a).multiply(BigInteger.valueOf(b))
            .divide(BigInteger.valueOf(c)).toLong()

    private fun mulRem(a: Long, b: Long, c: Long): Long =
        BigInteger.valueOf(a).multiply(BigInteger.valueOf(b))
            .remainder(BigInteger.valueOf(c)).toLong()

    private fun ceilDiv(value: Long, divisor: Long): Long {
        if (value <= 0L) return 0L
        if (divisor <= 0L) return Long.MAX_VALUE
        return value / divisor + if (value % divisor != 0L) 1L else 0L
    }
}
