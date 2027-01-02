package com.damir.budget.data

import androidx.room.withTransaction
import com.damir.budget.BuildConfig
import com.damir.budget.domain.CreditEngine
import com.damir.budget.domain.Dates
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.FundEngine
import com.damir.budget.domain.HistoryData
import com.damir.budget.domain.HistoryExportCounts
import com.damir.budget.domain.HistoryExportEngine
import com.damir.budget.domain.Money
import com.damir.budget.domain.PayoutSpec
import com.damir.budget.domain.PlanNeedKind
import com.damir.budget.domain.PersonDebtEngine
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.PersonDebtState
import com.damir.budget.domain.Recurrence
import com.damir.budget.domain.SalaryEngine
import com.damir.budget.domain.SalarySchedule
import com.damir.budget.domain.toSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.YearMonth

data class PayoutDraft(
    val id: Long? = null,
    val title: String,
    val amount: Long,
    val firstDueDate: LocalDate,
    val recurrence: Recurrence,
    val categoryId: Long? = null
)

data class SavingsGoalDraft(
    val name: String,
    val amount: Long
)

data class ReminderSnapshot(
    val pendingSalaryExpected: Long?,
    val salaryDay: Int?,
    val lines: List<String>
)

data class PlanAllocation(
    val kind: PlanNeedKind,
    val refId: Long,
    val amount: Long
)

class BudgetRepository(private val db: AppDatabase) {
    private val dao: BudgetDao = db.dao()
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    // ---------- Reactive streams ----------
    val categories: Flow<List<CategoryEntity>> = dao.observeCategories()
    val operations: Flow<List<OperationEntity>> = dao.observeOperations()
    val funds: Flow<List<FundEntity>> = dao.observeFunds()
    val savingsJars: Flow<List<SavingsJarEntity>> = dao.observeSavingsJars()
    val savingsGoals: Flow<List<SavingsGoalEntity>> = dao.observeSavingsGoals()
    val payoutRules: Flow<List<PayoutRuleEntity>> = dao.observePayoutRules()
    val credits: Flow<List<CreditEntity>> = dao.observeCredits()
    val creditPayments: Flow<List<CreditPaymentEntity>> = dao.observeCreditPayments()
    val personDebts: Flow<List<PersonDebtEntity>> = dao.observePersonDebts()
    val personDebtPayments: Flow<List<PersonDebtPaymentEntity>> = dao.observePersonDebtPayments()
    val salarySchedule: Flow<SalaryScheduleEntity?> = dao.observeSalarySchedule()
    val salarySkips: Flow<List<SalarySkipEntity>> = dao.observeSalarySkips()

    private fun now(): Long = System.currentTimeMillis()

    // ---------- Categories ----------
    suspend fun addCategory(name: String, type: CategoryType): Long = db.withTransaction {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Введите название категории" }
        require(clean.length <= 40) { "Слишком длинное название" }
        val duplicate = dao.getCategories().any { it.type == type && it.name.equals(clean, ignoreCase = true) }
        require(!duplicate) { "Такая категория уже есть" }
        dao.insertCategory(CategoryEntity(name = clean, type = type, isSystem = false))
    }

    suspend fun updateCategory(id: Long, name: String) = db.withTransaction {
        val category = dao.getCategory(id) ?: throw IllegalArgumentException("Категория не найдена")
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Введите название категории" }
        require(clean.length <= 40) { "Слишком длинное название" }
        val duplicate = dao.getCategories().any {
            it.id != id && it.type == category.type && it.name.equals(clean, ignoreCase = true)
        }
        require(!duplicate) { "Такая категория уже есть" }
        dao.updateCategory(category.copy(name = clean))
    }

    suspend fun deleteCategory(id: Long) = db.withTransaction {
        val category = dao.getCategory(id) ?: return@withTransaction
        require(!category.isSystem) { "Системную категорию удалить нельзя" }
        require(dao.countOperationsByCategory(id) == 0) { "Категория используется в операциях" }
        require(dao.countPayoutRulesByCategory(id) == 0) { "Категория используется в выплатах фондов" }
        dao.deleteCategory(category)
    }

    private suspend fun requireCategory(id: Long, type: CategoryType): CategoryEntity {
        val category = dao.getCategory(id) ?: throw IllegalArgumentException("Категория не найдена")
        require(category.type == type) {
            if (type == CategoryType.EXPENSE) "Нужна категория расхода" else "Нужна категория дохода"
        }
        return category
    }

    // ---------- Regular operations ----------
    suspend fun addIncome(date: LocalDate, amount: Long, categoryId: Long, note: String = ""): Long =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val category = requireCategory(categoryId, CategoryType.INCOME)
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.INCOME, title = category.name, amount = amount,
                    freeDelta = amount, incomeAmount = amount, categoryId = categoryId,
                    note = note.trim(), createdAt = now()
                )
            )
        }

    suspend fun addExpense(date: LocalDate, amount: Long, categoryId: Long, note: String = ""): Long =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val category = requireCategory(categoryId, CategoryType.EXPENSE)
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.EXPENSE, title = category.name, amount = amount,
                    freeDelta = -amount, expenseAmount = amount, categoryId = categoryId,
                    note = note.trim(), createdAt = now()
                )
            )
        }

    suspend fun updateRegularOperation(
        opId: Long,
        date: LocalDate,
        kind: OpKind,
        amount: Long,
        categoryId: Long,
        note: String
    ) = db.withTransaction {
        require(kind == OpKind.INCOME || kind == OpKind.EXPENSE) { "Недопустимый тип операции" }
        val old = dao.getOperation(opId) ?: throw IllegalArgumentException("Операция не найдена")
        require(old.kind == OpKind.INCOME || old.kind == OpKind.EXPENSE) {
            "Эту операцию нельзя редактировать здесь"
        }
        require(amount > 0L) { "Сумма должна быть больше нуля" }
        if (old.salaryMonthKey != null) {
            require(kind == OpKind.INCOME) { "Подтверждённую зарплату нельзя сделать расходом" }
        }
        val category = requireCategory(
            categoryId,
            if (kind == OpKind.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        )
        val isIncome = kind == OpKind.INCOME
        dao.updateOperation(
            old.copy(
                date = date, kind = kind, title = category.name, amount = amount,
                freeDelta = if (isIncome) amount else -amount,
                incomeAmount = if (isIncome) amount else 0L,
                expenseAmount = if (isIncome) 0L else amount,
                categoryId = categoryId, note = note.trim()
            )
        )
    }

    suspend fun adjustFreeBalance(targetBalance: Long, note: String = "", date: LocalDate = LocalDate.now()): Long =
        db.withTransaction {
            val current = dao.getFreeBalance()
            val delta = targetBalance - current
            if (delta == 0L) return@withTransaction 0L
            val title = note.trim().ifEmpty { "Корректировка баланса" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.ADJUSTMENT, title = title,
                    amount = kotlin.math.abs(delta), freeDelta = delta, createdAt = now()
                )
            )
        }

    /**
     * Deletes an operation and reverts materialized fund/debt reserves if needed.
     * Debt payments can only be reverted via cancelLast... in their cards.
     */
    suspend fun deleteOperation(opId: Long) = db.withTransaction {
        val op = dao.getOperation(opId) ?: return@withTransaction
        when (op.kind) {
            OpKind.INCOME, OpKind.EXPENSE, OpKind.ADJUSTMENT -> dao.deleteOperation(op)
            OpKind.FUND_PAYOUT, OpKind.RESERVE_IN, OpKind.RESERVE_OUT -> {
                val bucketDelta = -op.reserveDelta
                when {
                    op.fundId != null -> {
                        val fund = dao.getFund(op.fundId) ?: throw IllegalArgumentException("Фонд не найден")
                        val newBalance = fund.balance + bucketDelta
                        require(newBalance >= 0L) { "В фонде недостаточно денег для отмены этой операции" }
                        dao.updateFund(fund.copy(balance = newBalance))
                    }
                    op.creditId != null -> {
                        val credit = dao.getCredit(op.creditId) ?: throw IllegalArgumentException("Кредит не найден")
                        val newReserved = credit.reserved + bucketDelta
                        require(newReserved >= 0L) { "Отложенных на кредит средств недостаточно для отмены" }
                        dao.updateCredit(credit.copy(reserved = newReserved))
                    }
                    op.personDebtId != null -> {
                        val debt = dao.getPersonDebt(op.personDebtId) ?: throw IllegalArgumentException("Долг не найден")
                        val newReserved = debt.reserved + bucketDelta
                        require(newReserved >= 0L) { "Отложенных на долг средств недостаточно для отмены" }
                        dao.updatePersonDebt(debt.copy(reserved = newReserved))
                    }
                }
                dao.deleteOperation(op)
            }
            OpKind.CREDIT_PAYMENT ->
                throw IllegalArgumentException("Платёж по кредиту отменяется в карточке кредита (последний платёж)")
            OpKind.PERSON_DEBT_PAYMENT, OpKind.PERSON_DEBT_COLLECTION ->
                throw IllegalArgumentException("Платёж по долгу отменяется в карточке долга (последний платёж)")
            OpKind.LOAN_RECEIVED, OpKind.LOAN_ISSUED ->
                throw IllegalArgumentException("Операция связана с долгом. Удалить её можно вместе с долгом, пока платежей не было.")
            OpKind.SAVINGS_IN, OpKind.SAVINGS_OUT, OpKind.SAVINGS_PAYOUT -> {
                val jarId = op.savingsJarId ?: throw IllegalArgumentException("Копилка не найдена")
                val jar = dao.getSavingsJar(jarId) ?: throw IllegalArgumentException("Копилка не найдена")
                val newBalance = jar.balance - op.reserveDelta
                require(newBalance >= 0L) { "В копилке недостаточно денег для отмены этой операции" }
                dao.updateSavingsJar(jar.copy(balance = newBalance))
                dao.deleteOperation(op)
            }
        }
    }

    // ---------- Funds ----------
    private suspend fun resolveFundCategory(preferred: Long?): Long {
        val id = preferred ?: AppDatabase.CATEGORY_OTHER_EXPENSE
        val cat = dao.getCategory(id)
        return if (cat != null && cat.type == CategoryType.EXPENSE) id else AppDatabase.CATEGORY_OTHER_EXPENSE
    }

    private suspend fun insertRule(fundId: Long, draft: PayoutDraft): Long {
        val title = draft.title.trim().ifEmpty { "Выплата" }
        require(draft.amount > 0L) { "Сумма выплаты должна быть больше нуля" }
        val categoryId = resolveFundCategory(draft.categoryId)
        return dao.insertPayoutRule(
            PayoutRuleEntity(
                fundId = fundId, title = title, amount = draft.amount,
                firstDueDate = draft.firstDueDate, recurrence = draft.recurrence,
                categoryId = categoryId, createdAt = now()
            )
        )
    }

    suspend fun createFund(name: String, note: String, payouts: List<PayoutDraft>): Long = db.withTransaction {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Введите название фонда" }
        val fundId = dao.insertFund(FundEntity(name = cleanName, note = note.trim(), balance = 0L, createdAt = now()))
        payouts.forEach { insertRule(fundId, it) }
        fundId
    }

    suspend fun updateFund(fundId: Long, name: String, note: String, payouts: List<PayoutDraft>) = db.withTransaction {
        val fund = dao.getFund(fundId) ?: throw IllegalArgumentException("Фонд не найден")
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Введите название фонда" }
        val existing = dao.getRulesForFund(fundId).associateBy { it.id }
        val kept = payouts.mapNotNull { it.id }.toSet()
        existing.values.filter { it.id !in kept }.forEach { dao.deletePayoutRule(it) }

        dao.updateFund(fund.copy(name = cleanName, note = note.trim()))
        payouts.forEach { draft ->
            val title = draft.title.trim().ifEmpty { "Выплата" }
            require(draft.amount > 0L) { "Сумма выплаты должна быть больше нуля" }
            val categoryId = resolveFundCategory(draft.categoryId)
            val old = draft.id?.let { existing[it] }
            if (old != null) {
                dao.updatePayoutRule(
                    old.copy(
                        title = title, amount = draft.amount, firstDueDate = draft.firstDueDate,
                        recurrence = draft.recurrence, categoryId = categoryId
                    )
                )
            } else {
                insertRule(fundId, draft)
            }
        }
    }

    suspend fun deleteFund(fundId: Long) = db.withTransaction {
        val fund = dao.getFund(fundId) ?: return@withTransaction
        require(fund.balance == 0L) { "В фонде ещё есть деньги. Сначала верните их на свободные." }
        val ops = dao.getOperationsByFund(fundId)
        require(ops.isEmpty()) { "В фонде уже есть история операций — удалить его нельзя" }
        dao.getRulesForFund(fundId).forEach { dao.deletePayoutRule(it) }
        dao.deleteFund(fund)
    }

    suspend fun reserveToFund(fundId: Long, amount: Long, date: LocalDate = LocalDate.now(), note: String = "") =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val fund = dao.getFund(fundId) ?: throw IllegalArgumentException("Фонд не найден")
            require(dao.getFreeBalance() >= amount) { "Недостаточно свободных денег" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.RESERVE_IN, title = "В фонд «${fund.name}»",
                    amount = amount, freeDelta = -amount, reserveDelta = amount, fundId = fundId,
                    note = note.trim(), createdAt = now()
                )
            )
            dao.updateFund(fund.copy(balance = fund.balance + amount))
        }

    suspend fun releaseFromFund(fundId: Long, amount: Long, date: LocalDate = LocalDate.now(), note: String = "") =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val fund = dao.getFund(fundId) ?: throw IllegalArgumentException("Фонд не найден")
            require(fund.balance >= amount) { "В фонде только ${Money.format(fund.balance)}" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.RESERVE_OUT, title = "Из фонда «${fund.name}»",
                    amount = amount, freeDelta = amount, reserveDelta = -amount, fundId = fundId,
                    note = note.trim(), createdAt = now()
                )
            )
            dao.updateFund(fund.copy(balance = fund.balance - amount))
        }

    suspend fun payFundPayout(
        fundId: Long,
        ruleId: Long,
        dueDate: LocalDate,
        amount: Long,
        paidDate: LocalDate,
        categoryId: Long?,
        note: String = ""
    ): Long = db.withTransaction {
        require(amount > 0L) { "Сумма выплаты должна быть больше нуля" }
        val fund = dao.getFund(fundId) ?: throw IllegalArgumentException("Фонд не найден")
        val rule = dao.getPayoutRule(ruleId) ?: throw IllegalArgumentException("Выплата не найдена")
        require(rule.fundId == fundId) { "Выплата относится к другому фонду" }
        val next = FundEngine.nextOccurrence(rule.toSpec(), dao.getPaidPayoutDates(ruleId).toSet())
            ?: throw IllegalArgumentException("Эта выплата уже закрыта")
        require(next.dueDate == dueDate) { "График выплат изменился. Обновите экран." }
        val category = requireCategory(
            resolveFundCategory(categoryId ?: rule.categoryId),
            CategoryType.EXPENSE
        )
        val reserveUsed = minOf(fund.balance, amount)
        val freePart = amount - reserveUsed
        val opId = dao.insertOperation(
            OperationEntity(
                date = paidDate, kind = OpKind.FUND_PAYOUT, title = "Выплата: ${rule.title}",
                amount = amount, freeDelta = -freePart, reserveDelta = -reserveUsed,
                expenseAmount = amount, categoryId = category.id, fundId = fundId,
                payoutRuleId = ruleId, payoutDueDate = dueDate, note = note.trim(), createdAt = now()
            )
        )
        if (reserveUsed > 0L) dao.updateFund(fund.copy(balance = fund.balance - reserveUsed))
        opId
    }

    // ---------- Savings jars ----------
    private fun normalizeGoals(goals: List<SavingsGoalDraft>): List<Pair<String, Long>> {
        return goals.mapIndexed { index, goal ->
            val clean = goal.name.trim()
            require(clean.isNotEmpty()) { "Введите название цели ${index + 1}" }
            require(clean.length <= 60) { "Слишком длинное название цели" }
            require(goal.amount > 0L) { "Сумма цели «$clean» должна быть больше нуля" }
            clean to goal.amount
        }
    }

    private suspend fun insertGoals(jarId: Long, goals: List<Pair<String, Long>>, createdAt: Long) {
        goals.forEachIndexed { index, (name, amount) ->
            dao.insertSavingsGoal(
                SavingsGoalEntity(
                    jarId = jarId, name = name, amount = amount,
                    orderIndex = index, createdAt = createdAt + index
                )
            )
        }
    }

    suspend fun createSavingsJar(
        name: String,
        note: String,
        targetAmount: Long,
        monthlyAmount: Long,
        targetDate: LocalDate?,
        goals: List<SavingsGoalDraft>
    ): Long = db.withTransaction {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Введите название копилки" }
        require(cleanName.length <= 60) { "Слишком длинное название копилки" }
        require(targetAmount > 0L) { "Цель копилки должна быть больше нуля" }
        require(monthlyAmount >= 0L) { "Ежемесячный взнос не может быть отрицательным" }
        val normalized = normalizeGoals(goals)
        val goalsSum = normalized.sumOf { it.second }
        require(goalsSum <= targetAmount) {
            "Суммы целей (${Money.format(goalsSum)}) больше общей цели копилки (${Money.format(targetAmount)})"
        }
        val ts = now()
        val jarId = dao.insertSavingsJar(
            SavingsJarEntity(
                name = cleanName, note = note.trim(), targetAmount = targetAmount,
                monthlyAmount = monthlyAmount, targetDate = targetDate, balance = 0L,
                archived = false, createdAt = ts
            )
        )
        insertGoals(jarId, normalized, ts)
        jarId
    }

    suspend fun updateSavingsJar(
        jarId: Long,
        name: String,
        note: String,
        targetAmount: Long,
        monthlyAmount: Long,
        targetDate: LocalDate?,
        goals: List<SavingsGoalDraft>
    ) = db.withTransaction {
        val jar = dao.getSavingsJar(jarId) ?: throw IllegalArgumentException("Копилка не найдена")
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Введите название копилки" }
        require(cleanName.length <= 60) { "Слишком длинное название копилки" }
        require(targetAmount > 0L) { "Цель копилки должна быть больше нуля" }
        require(monthlyAmount >= 0L) { "Ежемесячный взнос не может быть отрицательным" }
        val normalized = normalizeGoals(goals)
        val goalsSum = normalized.sumOf { it.second }
        require(goalsSum <= targetAmount) {
            "Суммы целей (${Money.format(goalsSum)}) больше общей цели копилки (${Money.format(targetAmount)})"
        }
        dao.updateSavingsJar(
            jar.copy(
                name = cleanName, note = note.trim(), targetAmount = targetAmount,
                monthlyAmount = monthlyAmount, targetDate = targetDate
            )
        )
        // Goals have no own balances: saved amounts are derived from the common jar balance,
        // so replacing the goal list is always safe.
        dao.deleteGoalsForJar(jarId)
        insertGoals(jarId, normalized, now())
    }

    suspend fun setSavingsJarArchived(jarId: Long, archived: Boolean) = db.withTransaction {
        val jar = dao.getSavingsJar(jarId) ?: throw IllegalArgumentException("Копилка не найдена")
        dao.updateSavingsJar(
            jar.copy(archived = archived, archivedAt = if (archived) now() else null)
        )
    }

    suspend fun deleteSavingsJar(jarId: Long) = db.withTransaction {
        val jar = dao.getSavingsJar(jarId) ?: return@withTransaction
        require(jar.balance == 0L) { "В копилке ещё есть деньги. Сначала верните их на свободные." }
        require(dao.getOperationsBySavingsJar(jarId).isEmpty()) {
            "В копилке уже есть история операций — удалить её нельзя. Можно отправить в архив."
        }
        dao.deleteGoalsForJar(jarId)
        dao.deleteSavingsJar(jar)
    }

    suspend fun depositToSavingsJar(
        jarId: Long,
        amount: Long,
        date: LocalDate = LocalDate.now(),
        note: String = ""
    ) = db.withTransaction {
        require(amount > 0L) { "Сумма должна быть больше нуля" }
        val jar = dao.getSavingsJar(jarId) ?: throw IllegalArgumentException("Копилка не найдена")
        require(!jar.archived) { "Копилка в архиве — пополнение недоступно" }
        require(dao.getFreeBalance() >= amount) { "Недостаточно свободных денег" }
        dao.insertOperation(
            OperationEntity(
                date = date, kind = OpKind.SAVINGS_IN, title = "В копилку «${jar.name}»",
                amount = amount, freeDelta = -amount, reserveDelta = amount, savingsJarId = jarId,
                note = note.trim(), createdAt = now()
            )
        )
        dao.updateSavingsJar(jar.copy(balance = jar.balance + amount))
    }

    suspend fun withdrawFromSavingsJar(
        jarId: Long,
        amount: Long,
        date: LocalDate = LocalDate.now(),
        note: String = ""
    ) = db.withTransaction {
        require(amount > 0L) { "Сумма должна быть больше нуля" }
        val jar = dao.getSavingsJar(jarId) ?: throw IllegalArgumentException("Копилка не найдена")
        require(jar.balance >= amount) { "В копилке только ${Money.format(jar.balance)}" }
        dao.insertOperation(
            OperationEntity(
                date = date, kind = OpKind.SAVINGS_OUT, title = "Из копилки «${jar.name}»",
                amount = amount, freeDelta = amount, reserveDelta = -amount, savingsJarId = jarId,
                note = note.trim(), createdAt = now()
            )
        )
        dao.updateSavingsJar(jar.copy(balance = jar.balance - amount))
    }

    suspend fun spendFromSavingsJar(
        jarId: Long,
        amount: Long,
        categoryId: Long,
        date: LocalDate = LocalDate.now(),
        note: String = ""
    ) = db.withTransaction {
        require(amount > 0L) { "Сумма должна быть больше нуля" }
        val jar = dao.getSavingsJar(jarId) ?: throw IllegalArgumentException("Копилка не найдена")
        require(jar.balance >= amount) { "В копилке только ${Money.format(jar.balance)}" }
        val category = requireCategory(categoryId, CategoryType.EXPENSE)
        dao.insertOperation(
            OperationEntity(
                date = date, kind = OpKind.SAVINGS_PAYOUT, title = "Трата из копилки: ${jar.name}",
                amount = amount, freeDelta = 0L, reserveDelta = -amount, expenseAmount = amount,
                categoryId = category.id, savingsJarId = jarId, note = note.trim(), createdAt = now()
            )
        )
        dao.updateSavingsJar(jar.copy(balance = jar.balance - amount))
    }

    // ---------- Credits ----------
    suspend fun createCredit(
        name: String,
        balance: Long,
        annualRateBp: Long,
        mandatoryPayment: Long,
        plannedExtra: Long,
        nextDueDate: LocalDate,
        addToFree: Boolean = false,
        loanDate: LocalDate = LocalDate.now()
    ): Long = db.withTransaction {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Введите название кредита" }
        require(balance > 0L) { "Остаток долга должен быть больше нуля" }
        require(mandatoryPayment > 0L) { "Обязательный платёж должен быть больше нуля" }
        require(annualRateBp >= 0L) { "Ставка не может быть отрицательной" }
        require(plannedExtra >= 0L) { "Досрочный платёж не может быть отрицательным" }
        val state = CreditEngine.newState(
            balance = balance, annualRateBp = annualRateBp,
            mandatoryPayment = mandatoryPayment, plannedExtra = plannedExtra,
            anchorDate = nextDueDate
        )
        val ts = now()
        val id = dao.insertCredit(
            CreditEntity(
                name = cleanName, initialPrincipal = balance, balance = balance,
                annualRateBp = annualRateBp, mandatoryPayment = mandatoryPayment,
                plannedExtra = state.plannedExtra, anchorDate = nextDueDate, paidPeriods = 0,
                targetPeriods = state.targetPeriods, reserved = 0L, closed = false,
                lastTermsChangeAt = ts, createdAt = ts
            )
        )
        if (addToFree) {
            dao.insertOperation(
                OperationEntity(
                    date = loanDate, kind = OpKind.LOAN_RECEIVED, title = "Получено в долг: $cleanName",
                    amount = balance, freeDelta = balance, creditId = id, createdAt = ts
                )
            )
        }
        id
    }

    suspend fun editCreditTerms(
        creditId: Long,
        name: String,
        balance: Long,
        annualRateBp: Long,
        mandatoryPayment: Long,
        plannedExtra: Long,
        nextDueDate: LocalDate
    ) = db.withTransaction {
        val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
        require(!credit.closed) { "Кредит уже закрыт" }
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Введите название кредита" }
        require(balance > 0L) { "Остаток долга должен быть больше нуля" }
        require(mandatoryPayment > 0L) { "Обязательный платёж должен быть больше нуля" }
        require(annualRateBp >= 0L) { "Ставка не может быть отрицательной" }
        require(plannedExtra >= 0L) { "Досрочный платёж не может быть отрицательным" }
        val newState = CreditEngine.withTerms(
            state = credit.toPlanState(),
            balance = balance, annualRateBp = annualRateBp,
            mandatoryPayment = mandatoryPayment, plannedExtra = plannedExtra,
            nextDueDate = nextDueDate
        )
        // A manual restatement of the balance is not a payment: keep the actually repaid
        // principal unchanged and shift the progress base by the same delta.
        val actualRepaid = (credit.initialPrincipal - credit.balance).coerceAtLeast(0L)
        dao.updateCredit(
            credit.copy(
                name = cleanName, initialPrincipal = balance + actualRepaid, balance = balance,
                annualRateBp = annualRateBp,
                mandatoryPayment = mandatoryPayment, plannedExtra = newState.plannedExtra,
                anchorDate = newState.anchorDate, paidPeriods = newState.paidPeriods,
                targetPeriods = newState.targetPeriods, lastTermsChangeAt = now()
            )
        )
    }

    suspend fun setCreditExtra(creditId: Long, extra: Long) = db.withTransaction {
        val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
        require(!credit.closed) { "Кредит уже закрыт" }
        require(extra >= 0L) { "Досрочный платёж не может быть отрицательным" }
        val newState = CreditEngine.withExtra(credit.toPlanState(), extra)
        dao.updateCredit(
            credit.copy(
                plannedExtra = newState.plannedExtra,
                targetPeriods = newState.targetPeriods,
                lastTermsChangeAt = now()
            )
        )
    }

    suspend fun setCreditTargetDate(creditId: Long, targetDate: LocalDate) = db.withTransaction {
        val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
        require(!credit.closed) { "Кредит уже закрыт" }
        val state = credit.toPlanState()
        require(!targetDate.isBefore(state.nextDueDate)) {
            "Дата закрытия не может быть раньше ближайшего платежа (${Dates.format(state.nextDueDate)})"
        }
        val periods = Dates.monthsInclusive(state.nextDueDate, targetDate)
        val newState = CreditEngine.withTargetPeriods(state, periods)
        dao.updateCredit(
            credit.copy(
                plannedExtra = newState.plannedExtra,
                targetPeriods = newState.targetPeriods,
                lastTermsChangeAt = now()
            )
        )
    }

    suspend fun reserveToCredit(creditId: Long, amount: Long, date: LocalDate = LocalDate.now(), note: String = "") =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
            require(!credit.closed) { "Кредит уже закрыт" }
            require(dao.getFreeBalance() >= amount) { "Недостаточно свободных денег" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.RESERVE_IN, title = "На кредит «${credit.name}»",
                    amount = amount, freeDelta = -amount, reserveDelta = amount, creditId = creditId,
                    note = note.trim(), createdAt = now()
                )
            )
            dao.updateCredit(credit.copy(reserved = credit.reserved + amount))
        }

    suspend fun releaseFromCredit(creditId: Long, amount: Long, date: LocalDate = LocalDate.now(), note: String = "") =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
            require(credit.reserved >= amount) { "На кредите отложено только ${Money.format(credit.reserved)}" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.RESERVE_OUT, title = "Возврат с кредита «${credit.name}»",
                    amount = amount, freeDelta = amount, reserveDelta = -amount, creditId = creditId,
                    note = note.trim(), createdAt = now()
                )
            )
            dao.updateCredit(credit.copy(reserved = credit.reserved - amount))
        }

    suspend fun payCredit(creditId: Long, earlyInput: Long, paidDate: LocalDate, note: String = ""): CreditPaymentEntity =
        db.withTransaction {
            val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
            require(!credit.closed) { "Кредит уже закрыт" }
            val state = credit.toPlanState()
            val outcome = CreditEngine.applyPayment(state, earlyInput.coerceAtLeast(0L))
            val total = outcome.totalPaid
            require(total > 0L) { "Сумма платежа должна быть больше нуля" }
            val reserveUsed = minOf(credit.reserved, total)
            val freePaid = total - reserveUsed
            val ts = now()
            val opId = dao.insertOperation(
                OperationEntity(
                    date = paidDate, kind = OpKind.CREDIT_PAYMENT,
                    title = if (outcome.closed) "Погашение кредита: ${credit.name}" else "Платёж по кредиту: ${credit.name}",
                    amount = total, freeDelta = -freePaid, reserveDelta = -reserveUsed,
                    expenseAmount = total, categoryId = AppDatabase.CATEGORY_CREDITS,
                    creditId = creditId, note = note.trim(), createdAt = ts
                )
            )
            val payment = CreditPaymentEntity(
                creditId = creditId, dueDate = outcome.dueDate, paidDate = paidDate,
                mandatoryPaid = outcome.mandatoryPaid, interest = outcome.interest,
                earlyPaid = outcome.earlyPaid, principalPaid = outcome.principalPaid,
                totalPaid = total, balanceBefore = outcome.balanceBefore, balanceAfter = outcome.balanceAfter,
                plannedExtraBefore = state.plannedExtra, plannedExtraAfter = outcome.newPlannedExtra,
                targetPeriodsBefore = state.targetPeriods, targetPeriodsAfter = outcome.newTargetPeriods,
                paidPeriodsBefore = state.paidPeriods, reserveUsed = reserveUsed, freePaid = freePaid,
                operationId = opId, targetShifted = outcome.targetShifted, closed = outcome.closed, createdAt = ts
            )
            val paymentId = dao.insertCreditPayment(payment)
            dao.getOperation(opId)?.let { dao.updateOperation(it.copy(creditPaymentId = paymentId)) }

            var newReserved = credit.reserved - reserveUsed
            if (outcome.closed && newReserved > 0L) {
                val leftover = newReserved
                dao.insertOperation(
                    OperationEntity(
                        date = paidDate, kind = OpKind.RESERVE_OUT,
                        title = "Возврат остатка резерва: ${credit.name}", amount = leftover,
                        freeDelta = leftover, reserveDelta = -leftover, creditId = creditId,
                        note = "Кредит закрыт", createdAt = ts + 1
                    )
                )
                newReserved = 0L
            }
            dao.updateCredit(
                credit.copy(
                    balance = outcome.newState.balance, plannedExtra = outcome.newPlannedExtra,
                    paidPeriods = outcome.newState.paidPeriods, targetPeriods = outcome.newTargetPeriods,
                    reserved = newReserved, closed = outcome.closed,
                    closedDate = if (outcome.closed) paidDate else null
                )
            )
            payment.copy(id = paymentId)
        }

    suspend fun cancelLastCreditPayment(creditId: Long, paymentId: Long) = db.withTransaction {
        val credit = dao.getCredit(creditId) ?: throw IllegalArgumentException("Кредит не найден")
        val last = dao.getLastCreditPayment(creditId) ?: throw IllegalArgumentException("Платежей нет")
        require(last.id == paymentId) { "Отменить можно только последний платёж" }
        require(credit.lastTermsChangeAt <= last.createdAt) {
            "После этого платежа условия кредита менялись — отмена невозможна"
        }
        dao.getOperation(last.operationId)?.let { dao.deleteOperation(it) }
        dao.deleteCreditPaymentById(last.id)
        dao.updateCredit(
            credit.copy(
                balance = last.balanceBefore, plannedExtra = last.plannedExtraBefore,
                paidPeriods = last.paidPeriodsBefore, targetPeriods = last.targetPeriodsBefore,
                reserved = credit.reserved + last.reserveUsed, closed = false, closedDate = null
            )
        )
    }

    suspend fun deleteCredit(creditId: Long) = db.withTransaction {
        val credit = dao.getCredit(creditId) ?: return@withTransaction
        require(dao.getCreditPayments(creditId).isEmpty()) { "По кредиту уже были платежи — удалить его нельзя" }
        require(credit.reserved == 0L) { "Сначала верните деньги, отложенные на кредит" }
        dao.deleteOperationsByCredit(creditId)
        dao.deleteCredit(credit)
    }

    // ---------- Personal debts ----------
    private fun normalizePersonState(
        principal: Long,
        annualRateBp: Long,
        mode: PersonDebtMode,
        startDate: LocalDate,
        nextPaymentDate: LocalDate,
        endDate: LocalDate
    ): PersonDebtState {
        val normalizedNext = if (mode == PersonDebtMode.AT_END) endDate else nextPaymentDate
        return PersonDebtState(
            principal = principal, annualRateBp = annualRateBp, mode = mode,
            nextPaymentDate = normalizedNext, endDate = endDate, startDate = startDate,
            paymentDay = normalizedNext.dayOfMonth
        ).also { PersonDebtEngine.validate(it) }
    }

    suspend fun createPersonDebt(
        personName: String,
        direction: DebtDirection,
        note: String,
        principal: Long,
        annualRateBp: Long,
        mode: PersonDebtMode,
        startDate: LocalDate,
        nextPaymentDate: LocalDate,
        endDate: LocalDate,
        moveMoney: Boolean = false,
        movementDate: LocalDate = LocalDate.now()
    ): Long = db.withTransaction {
        val cleanName = personName.trim()
        require(cleanName.isNotEmpty()) { "Введите имя человека" }
        require(principal > 0L) { "Сумма долга должна быть больше нуля" }
        require(annualRateBp >= 0L) { "Ставка не может быть отрицательной" }
        val state = normalizePersonState(principal, annualRateBp, mode, startDate, nextPaymentDate, endDate)
        val ts = now()
        val id = dao.insertPersonDebt(
            PersonDebtEntity(
                personName = cleanName, direction = direction, note = note.trim(),
                initialPrincipal = principal, principalBalance = principal,
                annualRateBp = annualRateBp, mode = mode, startDate = startDate,
                nextPaymentDate = state.nextPaymentDate, endDate = endDate,
                paymentDay = state.paymentDay, reserved = 0L, closed = false,
                lastTermsChangeAt = ts, createdAt = ts
            )
        )
        if (moveMoney) {
            if (direction == DebtDirection.OWED_BY_ME) {
                dao.insertOperation(
                    OperationEntity(
                        date = movementDate, kind = OpKind.LOAN_RECEIVED,
                        title = "Получено в долг: $cleanName", amount = principal,
                        freeDelta = principal, personDebtId = id, note = note.trim(), createdAt = ts
                    )
                )
            } else {
                require(dao.getFreeBalance() >= principal) {
                    "Недостаточно свободных денег, чтобы выдать ${Money.format(principal)}"
                }
                dao.insertOperation(
                    OperationEntity(
                        date = movementDate, kind = OpKind.LOAN_ISSUED,
                        title = "Выдано в долг: $cleanName", amount = principal,
                        freeDelta = -principal, personDebtId = id, note = note.trim(), createdAt = ts
                    )
                )
            }
        }
        id
    }

    suspend fun editPersonDebt(
        debtId: Long,
        personName: String,
        note: String,
        principal: Long,
        annualRateBp: Long,
        mode: PersonDebtMode,
        startDate: LocalDate,
        nextPaymentDate: LocalDate,
        endDate: LocalDate
    ) = db.withTransaction {
        val debt = dao.getPersonDebt(debtId) ?: throw IllegalArgumentException("Долг не найден")
        require(!debt.closed) { "Долг уже закрыт" }
        val cleanName = personName.trim()
        require(cleanName.isNotEmpty()) { "Введите имя человека" }
        require(principal > 0L) { "Сумма долга должна быть больше нуля" }
        require(annualRateBp >= 0L) { "Ставка не может быть отрицательной" }
        val state = normalizePersonState(principal, annualRateBp, mode, startDate, nextPaymentDate, endDate)
        // A manual restatement of the debt is not a payment: keep the actually repaid
        // principal unchanged so "Погашено" does not grow out of thin air.
        val actualRepaid = (debt.initialPrincipal - debt.principalBalance).coerceAtLeast(0L)
        dao.updatePersonDebt(
            debt.copy(
                personName = cleanName, note = note.trim(),
                initialPrincipal = principal + actualRepaid, principalBalance = principal,
                annualRateBp = annualRateBp, mode = mode, startDate = startDate,
                nextPaymentDate = state.nextPaymentDate, endDate = endDate,
                paymentDay = state.paymentDay, lastTermsChangeAt = now()
            )
        )
    }

    suspend fun reserveToPersonDebt(debtId: Long, amount: Long, date: LocalDate = LocalDate.now(), note: String = "") =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val debt = dao.getPersonDebt(debtId) ?: throw IllegalArgumentException("Долг не найден")
            require(debt.direction == DebtDirection.OWED_BY_ME) { "Откладывать можно только на свои долги" }
            require(!debt.closed) { "Долг уже закрыт" }
            require(dao.getFreeBalance() >= amount) { "Недостаточно свободных денег" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.RESERVE_IN, title = "На долг: ${debt.personName}",
                    amount = amount, freeDelta = -amount, reserveDelta = amount,
                    personDebtId = debtId, note = note.trim(), createdAt = now()
                )
            )
            dao.updatePersonDebt(debt.copy(reserved = debt.reserved + amount))
        }

    suspend fun releaseFromPersonDebt(debtId: Long, amount: Long, date: LocalDate = LocalDate.now(), note: String = "") =
        db.withTransaction {
            require(amount > 0L) { "Сумма должна быть больше нуля" }
            val debt = dao.getPersonDebt(debtId) ?: throw IllegalArgumentException("Долг не найден")
            require(debt.reserved >= amount) { "Отложено только ${Money.format(debt.reserved)}" }
            dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.RESERVE_OUT, title = "Возврат резерва: ${debt.personName}",
                    amount = amount, freeDelta = amount, reserveDelta = -amount,
                    personDebtId = debtId, note = note.trim(), createdAt = now()
                )
            )
            dao.updatePersonDebt(debt.copy(reserved = debt.reserved - amount))
        }

    suspend fun payPersonDebt(debtId: Long, amountInput: Long, paidDate: LocalDate, note: String = ""): PersonDebtPaymentEntity =
        db.withTransaction {
            val debt = dao.getPersonDebt(debtId) ?: throw IllegalArgumentException("Долг не найден")
            require(!debt.closed) { "Долг уже закрыт" }
            val outcome = PersonDebtEngine.applyPayment(debt.toState(), amountInput, paidDate)
            val amount = outcome.amount
            require(amount > 0L) { "Сумма платежа должна быть больше нуля" }
            val isPay = debt.direction == DebtDirection.OWED_BY_ME
            val reserveUsed = if (isPay) minOf(debt.reserved, amount) else 0L
            val freePart = if (isPay) amount - reserveUsed else amount
            val ts = now()
            val opId: Long
            if (isPay) {
                opId = dao.insertOperation(
                    OperationEntity(
                        date = paidDate, kind = OpKind.PERSON_DEBT_PAYMENT,
                        title = if (outcome.closed) "Погашен долг: ${debt.personName}" else "Платёж по долгу: ${debt.personName}",
                        amount = amount, freeDelta = -freePart, reserveDelta = -reserveUsed,
                        expenseAmount = amount, categoryId = AppDatabase.CATEGORY_PERSON_DEBT,
                        personDebtId = debtId, note = note.trim(), createdAt = ts
                    )
                )
            } else {
                val income = outcome.interestPart
                opId = dao.insertOperation(
                    OperationEntity(
                        date = paidDate, kind = OpKind.PERSON_DEBT_COLLECTION,
                        title = if (outcome.closed) "Долг возвращён: ${debt.personName}" else "Возврат долга: ${debt.personName}",
                        amount = amount, freeDelta = amount, reserveDelta = 0L,
                        incomeAmount = income, expenseAmount = 0L,
                        categoryId = if (income > 0L) AppDatabase.CATEGORY_DEBT_INTEREST else null,
                        personDebtId = debtId, note = note.trim(), createdAt = ts
                    )
                )
            }
            val payment = PersonDebtPaymentEntity(
                personDebtId = debtId, dueDate = outcome.dueDate, paidDate = paidDate,
                amount = amount, interestPart = outcome.interestPart, principalPart = outcome.principalPart,
                principalBefore = outcome.principalBefore, principalAfter = outcome.principalAfter,
                nextDateBefore = outcome.nextDateBefore, nextDateAfter = outcome.nextDateAfter,
                periodsBefore = outcome.periodsRemainingBefore, reserveUsed = reserveUsed,
                operationId = opId, wasOverdue = outcome.wasOverdue, closed = outcome.closed, createdAt = ts
            )
            val paymentId = dao.insertPersonDebtPayment(payment)
            dao.getOperation(opId)?.let { dao.updateOperation(it.copy(personDebtPaymentId = paymentId)) }

            var newReserved = if (isPay) debt.reserved - reserveUsed else 0L
            if (outcome.closed && newReserved > 0L) {
                val leftover = newReserved
                dao.insertOperation(
                    OperationEntity(
                        date = paidDate, kind = OpKind.RESERVE_OUT,
                        title = "Возврат остатка резерва: ${debt.personName}", amount = leftover,
                        freeDelta = leftover, reserveDelta = -leftover, personDebtId = debtId,
                        note = "Долг закрыт", createdAt = ts + 1
                    )
                )
                newReserved = 0L
            }
            dao.updatePersonDebt(
                debt.copy(
                    principalBalance = outcome.principalAfter,
                    nextPaymentDate = outcome.nextDateAfter,
                    closed = outcome.closed,
                    closedDate = if (outcome.closed) paidDate else null,
                    reserved = newReserved
                )
            )
            payment.copy(id = paymentId)
        }

    suspend fun cancelLastPersonDebtPayment(debtId: Long, paymentId: Long) = db.withTransaction {
        val debt = dao.getPersonDebt(debtId) ?: throw IllegalArgumentException("Долг не найден")
        val last = dao.getLastPersonDebtPayment(debtId) ?: throw IllegalArgumentException("Платежей нет")
        require(last.id == paymentId) { "Отменить можно только последний платёж" }
        require(debt.lastTermsChangeAt <= last.createdAt) {
            "После этого платежа условия долга менялись — отмена невозможна"
        }
        dao.getOperation(last.operationId)?.let { dao.deleteOperation(it) }
        dao.deletePersonDebtPaymentById(last.id)
        dao.updatePersonDebt(
            debt.copy(
                principalBalance = last.principalBefore,
                nextPaymentDate = last.nextDateBefore,
                closed = false, closedDate = null,
                reserved = debt.reserved + last.reserveUsed
            )
        )
    }

    suspend fun deletePersonDebt(debtId: Long) = db.withTransaction {
        val debt = dao.getPersonDebt(debtId) ?: return@withTransaction
        require(dao.getPersonDebtPayments(debtId).isEmpty()) { "По долгу уже были платежи — удалить его нельзя" }
        require(debt.reserved == 0L) { "Сначала верните отложенные на долг деньги" }
        dao.deleteOperationsByPersonDebt(debtId)
        dao.deletePersonDebt(debt)
    }

    /**
     * Atomically reserves the monthly plan amounts into funds, credits and personal debts.
     */
    suspend fun allocatePlan(allocations: List<PlanAllocation>, date: LocalDate = LocalDate.now()) =
        db.withTransaction {
            val active = allocations.filter { it.amount > 0L }
            require(active.isNotEmpty()) { "Нет сумм для откладывания" }
            active.forEach { require(it.amount > 0L) { "Сумма должна быть больше нуля" } }
            val total = active.sumOf { it.amount }
            require(dao.getFreeBalance() >= total) {
                "Недостаточно свободных денег: не хватает ${Money.format(total - dao.getFreeBalance())}"
            }
            val ts = now()
            active.forEachIndexed { index, item ->
                val createdAt = ts + index
                when (item.kind) {
                    PlanNeedKind.FUND -> {
                        val fund = dao.getFund(item.refId) ?: throw IllegalArgumentException("Фонд не найден")
                        dao.insertOperation(
                            OperationEntity(
                                date = date, kind = OpKind.RESERVE_IN, title = "В фонд «${fund.name}»",
                                amount = item.amount, freeDelta = -item.amount, reserveDelta = item.amount,
                                fundId = fund.id, note = "По плану на месяц", createdAt = createdAt
                            )
                        )
                        dao.updateFund(fund.copy(balance = fund.balance + item.amount))
                    }
                    PlanNeedKind.SAVINGS_JAR -> {
                        val jar = dao.getSavingsJar(item.refId) ?: throw IllegalArgumentException("Копилка не найдена")
                        require(!jar.archived) { "Копилка «${jar.name}» в архиве" }
                        dao.insertOperation(
                            OperationEntity(
                                date = date, kind = OpKind.SAVINGS_IN, title = "В копилку «${jar.name}»",
                                amount = item.amount, freeDelta = -item.amount, reserveDelta = item.amount,
                                savingsJarId = jar.id, note = "По плану на месяц", createdAt = createdAt
                            )
                        )
                        dao.updateSavingsJar(jar.copy(balance = jar.balance + item.amount))
                    }
                    PlanNeedKind.CREDIT -> {
                        val credit = dao.getCredit(item.refId) ?: throw IllegalArgumentException("Кредит не найден")
                        require(!credit.closed) { "Кредит «${credit.name}» уже закрыт" }
                        dao.insertOperation(
                            OperationEntity(
                                date = date, kind = OpKind.RESERVE_IN, title = "На кредит «${credit.name}»",
                                amount = item.amount, freeDelta = -item.amount, reserveDelta = item.amount,
                                creditId = credit.id, note = "По плану на месяц", createdAt = createdAt
                            )
                        )
                        dao.updateCredit(credit.copy(reserved = credit.reserved + item.amount))
                    }
                    PlanNeedKind.PERSON_DEBT -> {
                        val debt = dao.getPersonDebt(item.refId) ?: throw IllegalArgumentException("Долг не найден")
                        require(!debt.closed) { "Долг «${debt.personName}» уже закрыт" }
                        dao.insertOperation(
                            OperationEntity(
                                date = date, kind = OpKind.RESERVE_IN, title = "На долг: ${debt.personName}",
                                amount = item.amount, freeDelta = -item.amount, reserveDelta = item.amount,
                                personDebtId = debt.id, note = "По плану на месяц", createdAt = createdAt
                            )
                        )
                        dao.updatePersonDebt(debt.copy(reserved = debt.reserved + item.amount))
                    }
                }
            }
        }

    // ---------- Salary ----------
    suspend fun saveSalarySchedule(expectedAmount: Long, dayOfMonth: Int, enabled: Boolean) = db.withTransaction {
        require(dayOfMonth in 1..31) { "День зарплаты должен быть от 1 до 31" }
        require(expectedAmount > 0L) { "Ожидаемая сумма должна быть больше нуля" }
        val existing = dao.getSalarySchedule()
        dao.insertSalarySchedule(
            SalaryScheduleEntity(
                id = 1, expectedAmount = expectedAmount, dayOfMonth = dayOfMonth,
                enabled = enabled, createdAt = existing?.createdAt ?: now()
            )
        )
    }

    /**
     * Confirms the salary for the current month and posts it as income.
     * The operation date is the scheduled payday of this month.
     */
    suspend fun confirmSalary(actualAmount: Long, today: LocalDate = LocalDate.now(), note: String = ""): Long =
        db.withTransaction {
            require(actualAmount > 0L) { "Сумма зарплаты должна быть больше нуля" }
            val schedule = dao.getSalarySchedule() ?: throw IllegalArgumentException("Сначала настройте зарплату")
            val ym = YearMonth.from(today)
            val key = SalaryEngine.monthKey(ym)
            require(dao.countSalaryOperations(key) == 0) { "Зарплата за этот месяц уже подтверждена" }
            val category = requireCategory(AppDatabase.CATEGORY_SALARY, CategoryType.INCOME)
            val date = SalaryEngine.dueDateFor(ym, schedule.dayOfMonth)
            val opId = dao.insertOperation(
                OperationEntity(
                    date = date, kind = OpKind.INCOME, title = category.name, amount = actualAmount,
                    freeDelta = actualAmount, incomeAmount = actualAmount, categoryId = category.id,
                    salaryMonthKey = key, note = note.trim(), createdAt = now()
                )
            )
            dao.deleteSalarySkip(key)
            opId
        }

    suspend fun skipSalaryMonth(monthKey: String) = db.withTransaction {
        require(SalaryEngine.yearMonthFromKey(monthKey) != null) { "Неверный месяц" }
        if (dao.countSalaryOperations(monthKey) == 0) {
            dao.insertSalarySkip(SalarySkipEntity(monthKey = monthKey, createdAt = now()))
        }
    }

    suspend fun resetSalarySkip(monthKey: String) = db.withTransaction {
        dao.deleteSalarySkip(monthKey)
    }

    // ---------- Backup / export ----------
    suspend fun exportBackupJson(): String {
        val backup = BackupData(
            version = 2,
            exportedAt = now(),
            categories = dao.getCategories(),
            operations = dao.getOperations().sortedBy { it.id },
            funds = dao.getFunds(),
            savingsJars = dao.getSavingsJars(),
            savingsGoals = dao.getSavingsGoals(),
            payoutRules = dao.getPayoutRules(),
            credits = dao.getCredits(),
            creditPayments = dao.getAllCreditPayments(),
            personDebts = dao.getPersonDebts(),
            personDebtPayments = dao.getAllPersonDebtPayments(),
            salarySchedule = listOfNotNull(dao.getSalarySchedule()),
            salarySkips = dao.getSalarySkips()
        )
        return json.encodeToString(backup)
    }

    suspend fun importBackupJson(text: String) {
        val data: BackupData = try {
            json.decodeFromString<BackupData>(text)
        } catch (e: Exception) {
            throw IllegalArgumentException("Файл не похож на резервную копию приложения")
        }
        require(data.version in 1..2) { "Резервная копия создана несовместимой версией приложения" }
        db.withTransaction {
            dao.clearOperations()
            dao.clearSavingsGoals()
            dao.clearSavingsJars()
            dao.clearPayoutRules()
            dao.clearFunds()
            dao.clearCreditPayments()
            dao.clearCredits()
            dao.clearPersonDebtPayments()
            dao.clearPersonDebts()
            dao.clearSalarySkips()
            dao.clearSalarySchedule()
            dao.clearCategories()

            dao.insertCategories(data.categories)
            dao.insertCategoriesIgnore(AppDatabase.DEFAULT_CATEGORIES)
            dao.insertFunds(data.funds)
            dao.insertSavingsJars(data.savingsJars)
            dao.insertSavingsGoals(data.savingsGoals)
            dao.insertPayoutRules(data.payoutRules)
            dao.insertCredits(data.credits)
            dao.insertCreditPayments(data.creditPayments)
            dao.insertPersonDebts(data.personDebts)
            dao.insertPersonDebtPayments(data.personDebtPayments)
            dao.insertOperations(data.operations)
            dao.insertSalarySchedules(data.salarySchedule)
            dao.insertSalarySkips(data.salarySkips)
            // Backups made by 1.0.x/1.1.0 may contain inflated progress bases; repair them on import.
            dao.repairCreditProgressBases()
            dao.repairPersonDebtProgressBases()
        }
    }

    private suspend fun loadHistoryData(): HistoryData = HistoryData(
        operations = dao.getOperations(),
        categories = dao.getCategories(),
        funds = dao.getFunds(),
        payoutRules = dao.getPayoutRules(),
        savingsJars = dao.getSavingsJars(),
        savingsGoals = dao.getSavingsGoals(),
        credits = dao.getCredits(),
        creditPayments = dao.getAllCreditPayments(),
        personDebts = dao.getPersonDebts(),
        personDebtPayments = dao.getAllPersonDebtPayments(),
        salarySchedule = dao.getSalarySchedule(),
        salarySkips = dao.getSalarySkips()
    )

    suspend fun historyExportCounts(from: LocalDate, to: LocalDate): HistoryExportCounts =
        HistoryExportEngine.counts(loadHistoryData(), from, to)

    suspend fun exportHistoryMarkdown(
        from: LocalDate,
        to: LocalDate,
        generatedAt: LocalDate = LocalDate.now(),
        appVersion: String = BuildConfig.VERSION_NAME
    ): String = HistoryExportEngine.build(loadHistoryData(), from, to, generatedAt, appVersion)

    suspend fun exportOperationsCsv(): String {
        val ops = dao.getOperations().sortedWith(compareBy<OperationEntity> { it.date }.thenBy { it.id })
        val categories = dao.getCategories().associate { it.id to it.name }
        val sb = StringBuilder("\uFEFF")
        sb.append("Дата;Тип;Название;Категория;Сумма;Доход;Расход;Свободные;Резервы;Заметка\r\n")
        ops.forEach { op ->
            val cells = listOf(
                Dates.format(op.date),
                opKindLabel(op.kind),
                op.title,
                op.categoryId?.let { categories[it] } ?: "",
                Money.decimalString(op.amount).replace('.', ','),
                Money.decimalString(op.incomeAmount).replace('.', ','),
                Money.decimalString(op.expenseAmount).replace('.', ','),
                Money.decimalString(op.freeDelta).replace('.', ','),
                Money.decimalString(op.reserveDelta).replace('.', ','),
                op.note
            )
            sb.append(cells.joinToString(";") { csvCell(it) }).append("\r\n")
        }
        return sb.toString()
    }

    private fun csvCell(value: String): String {
        val needsQuotes = value.any { it == ';' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    private fun opKindLabel(kind: OpKind): String = when (kind) {
        OpKind.INCOME -> "Доход"
        OpKind.EXPENSE -> "Расход"
        OpKind.RESERVE_IN -> "Отложено в фонд/резерв"
        OpKind.RESERVE_OUT -> "Возврат из фонда/резерва"
        OpKind.FUND_PAYOUT -> "Выплата из фонда"
        OpKind.CREDIT_PAYMENT -> "Платёж по кредиту"
        OpKind.PERSON_DEBT_PAYMENT -> "Платёж по долгу"
        OpKind.PERSON_DEBT_COLLECTION -> "Возврат долга"
        OpKind.LOAN_RECEIVED -> "Получено в долг"
        OpKind.LOAN_ISSUED -> "Выдано в долг"
        OpKind.ADJUSTMENT -> "Корректировка баланса"
        OpKind.SAVINGS_IN -> "Отложено в копилку"
        OpKind.SAVINGS_OUT -> "Возврат из копилки"
        OpKind.SAVINGS_PAYOUT -> "Трата из копилки"
    }

    // ---------- Reminders snapshot ----------
    suspend fun reminderSnapshot(today: LocalDate): ReminderSnapshot {
        val scheduleEntity = dao.getSalarySchedule()
        val schedule = scheduleEntity?.let {
            SalarySchedule(expectedAmount = it.expectedAmount, dayOfMonth = it.dayOfMonth, enabled = it.enabled)
        }
        val confirmed = dao.getSalaryMonthKeys().toSet()
        val skipped = dao.getSalarySkips().map { it.monthKey }.toSet()
        val pendingSalary = if (schedule != null && SalaryEngine.isPending(schedule, today, confirmed, skipped)) {
            schedule.expectedAmount to schedule.dayOfMonth
        } else null

        data class Upcoming(val due: LocalDate, val text: String)
        val upcoming = ArrayList<Upcoming>()

        val rules = dao.getPayoutRules()
        dao.getFunds().forEach { fund ->
            val fundRules = rules.filter { it.fundId == fund.id }
            if (fundRules.isNotEmpty()) {
                val paidByRule = fundRules.associate { rule ->
                    rule.id to dao.getPaidPayoutDates(rule.id).toSet()
                }
                val plan = FundEngine.plan(fund.balance, FundEngine.upcoming(fundRules.map { it.toSpec() }, paidByRule), today)
                val nearest = plan.nearest
                if (nearest != null) {
                    val due = nearest.dueDate
                    val soon = !due.isAfter(today.plusDays(3)) || due.isBefore(today)
                    if (soon) {
                        val overdueText = if (plan.isOverdue) " (просрочено)" else ""
                        val what = if (plan.shortfall > 0L) {
                            "нужно ${Money.format(plan.shortfall)}"
                        } else {
                            "выплата ${Money.format(nearest.rule.amount)}"
                        }
                        upcoming += Upcoming(
                            due,
                            "Фонд «${fund.name}»: $what до ${Dates.formatShort(due)}$overdueText"
                        )
                    }
                }
            }
        }

        dao.getCredits().filter { !it.closed }.forEach { credit ->
            val defaults = CreditEngine.paymentDefaults(credit.toPlanState())
            val due = defaults.dueDate
            if (!due.isAfter(today.plusDays(3)) || due.isBefore(today)) {
                val overdueText = if (due.isBefore(today)) " (просрочено)" else ""
                upcoming += Upcoming(
                    due,
                    "Кредит «${credit.name}»: ${Money.format(defaults.plannedTotal)} до ${Dates.formatShort(due)}$overdueText"
                )
            }
        }

        dao.getPersonDebts().filter { !it.closed }.forEach { debt ->
            val projection = PersonDebtEngine.projection(debt.toState(), today)
            val due = projection.nextDueDate ?: return@forEach
            if (!due.isAfter(today.plusDays(3)) || due.isBefore(today)) {
                val lead = if (debt.direction == DebtDirection.OWED_BY_ME) "Долг «${debt.personName}»" else "Вам должны: ${debt.personName}"
                val overdueText = if (due.isBefore(today)) " (просрочено)" else ""
                upcoming += Upcoming(
                    due,
                    "$lead: ${Money.format(projection.scheduledPayment)} до ${Dates.formatShort(due)}$overdueText"
                )
            }
        }

        val sorted = upcoming.sortedBy { it.due }.take(6).map { it.text }
        return ReminderSnapshot(
            pendingSalaryExpected = pendingSalary?.first,
            salaryDay = pendingSalary?.second,
            lines = sorted
        )
    }
}
