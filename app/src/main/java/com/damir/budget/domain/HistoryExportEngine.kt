package com.damir.budget.domain

import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.CreditEntity
import com.damir.budget.data.CreditPaymentEntity
import com.damir.budget.data.FundEntity
import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.PayoutRuleEntity
import com.damir.budget.data.PersonDebtEntity
import com.damir.budget.data.PersonDebtPaymentEntity
import com.damir.budget.data.SalaryScheduleEntity
import com.damir.budget.data.SalarySkipEntity
import com.damir.budget.data.SavingsGoalEntity
import com.damir.budget.data.SavingsJarEntity
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

data class HistoryData(
    val operations: List<OperationEntity>,
    val categories: List<CategoryEntity>,
    val funds: List<FundEntity>,
    val payoutRules: List<PayoutRuleEntity>,
    val savingsJars: List<SavingsJarEntity>,
    val savingsGoals: List<SavingsGoalEntity>,
    val credits: List<CreditEntity>,
    val creditPayments: List<CreditPaymentEntity>,
    val personDebts: List<PersonDebtEntity>,
    val personDebtPayments: List<PersonDebtPaymentEntity>,
    val salarySchedule: SalaryScheduleEntity?,
    val salarySkips: List<SalarySkipEntity>
)

data class HistoryExportCounts(
    val operations: Int,
    val funds: Int,
    val jars: Int,
    val credits: Int,
    val debts: Int
)

/**
 * Builds a human- and AI-friendly Markdown document with the full financial history for a period:
 * summary, categories, monthly dynamics, all operations with comments, and the current state and
 * period movements of funds, savings jars, credits, personal debts and salary settings.
 */
object HistoryExportEngine {
    fun counts(data: HistoryData, from: LocalDate, to: LocalDate): HistoryExportCounts {
        val start = minOf(from, to)
        val end = maxOf(from, to)
        return HistoryExportCounts(
            operations = data.operations.count { !it.date.isBefore(start) && !it.date.isAfter(end) },
            funds = data.funds.size,
            jars = data.savingsJars.size,
            credits = data.credits.size,
            debts = data.personDebts.size
        )
    }

    fun build(
        data: HistoryData,
        from: LocalDate,
        to: LocalDate,
        generatedAt: LocalDate = LocalDate.now(),
        appVersion: String = ""
    ): String {
        val start = minOf(from, to)
        val end = maxOf(from, to)
        val categoryNames = data.categories.associate { it.id to it.name }
        val periodOps = data.operations
            .filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
            .sortedWith(compareBy<OperationEntity> { it.date }.thenBy { it.id })
        val report = ReportEngine.buildReport(data.operations, data.categories, start, end)
        val sb = StringBuilder()

        sb.append("# Финансовая история бюджета\n\n")
        sb.append("- **Период:** ${Dates.format(start)} — ${Dates.format(end)}\n")
        sb.append("- **Дата формирования:** ${Dates.format(generatedAt)}\n")
        if (appVersion.isNotBlank()) sb.append("- **Приложение:** Бюджет $appVersion\n")
        sb.append("- **Валюта:** российские рубли (₽); суммы записаны в рублях и копейках.\n\n")
        sb.append("**Как читать:** доходы увеличивают свободные деньги; расходы уменьшают их. ")
        sb.append("Переводы в фонды, резервы и копилки, а также возвраты из них — не расходы и не доходы. ")
        sb.append("Резервы — это отложенные деньги на цели и обязательства. ")
        sb.append("Состояния фондов, копилок, кредитов и долгов в разделах 5–8 указаны на дату формирования отчёта; ")
        sb.append("движения и платежи в них — за выбранный период.\n\n")

        // 1. Summary
        sb.append("## 1. Сводка за период\n\n")
        sb.append("- Доходы: **${Money.format(report.totals.income)}**\n")
        sb.append("- Расходы: **${Money.format(report.totals.expense)}**\n")
        sb.append("- Доходы минус расходы: **${Money.format(report.totals.balance)}**\n")
        sb.append("- Пополнено резервов (фонды, копилки, кредиты, долги): ${Money.format(report.totals.reserveIn)}\n")
        sb.append("- Использовано/возвращено из резервов: ${Money.format(report.totals.reserveOut)}\n")
        sb.append("- Чисто отложено в резервы: ${Money.format(report.totals.reserveNet)}\n")
        val freeAtStart = data.operations.filter { it.date.isBefore(start) }.sumOf { it.freeDelta }
        val freeAtEnd = data.operations.filter { !it.date.isAfter(end) }.sumOf { it.freeDelta }
        sb.append("- Свободные деньги на начало периода: ${Money.format(freeAtStart)}\n")
        sb.append("- Свободные деньги на конец периода: ${Money.format(freeAtEnd)}\n\n")

        // 2. Current state
        val freeNow = data.operations.sumOf { it.freeDelta }
        val fundsTotal = data.funds.sumOf { it.balance }
        val jarsTotal = data.savingsJars.sumOf { it.balance }
        val creditReserved = data.credits.sumOf { it.reserved }
        val debtReserved = data.personDebts.sumOf { it.reserved }
        val totalReserved = fundsTotal + jarsTotal + creditReserved + debtReserved
        sb.append("## 2. Текущее состояние (на дату формирования)\n\n")
        sb.append("- Свободные деньги: **${Money.format(freeNow)}**\n")
        sb.append("- В фондах: ${Money.format(fundsTotal)}\n")
        sb.append("- В копилках: ${Money.format(jarsTotal)}\n")
        sb.append("- Резервы на кредиты: ${Money.format(creditReserved)}\n")
        sb.append("- Резервы на долги людям: ${Money.format(debtReserved)}\n")
        sb.append("- Всего отложено: ${Money.format(totalReserved)}\n")
        sb.append("- Всего денег (свободные + отложенные): **${Money.format(freeNow + totalReserved)}**\n\n")

        // 3. Categories
        sb.append("## 3. Категории за период\n\n")
        appendCategoryTable(sb, "Расходы по категориям", report.expenseByCategory)
        appendCategoryTable(sb, "Доходы по категориям", report.incomeByCategory)

        // 4. Monthly dynamics
        sb.append("## 4. Динамика по месяцам\n\n")
        val months = periodOps.map { YearMonth.from(it.date) }.distinct().sorted()
        if (months.size <= 1) {
            sb.append("Период охватывает один месяц — помесячная динамика не строится.\n\n")
        } else {
            sb.append("| Месяц | Доходы | Расходы | Доходы − расходы |\n|---|---:|---:|---:|\n")
            months.forEach { ym ->
                val monthOps = periodOps.filter { YearMonth.from(it.date) == ym }
                val income = monthOps.sumOf { it.incomeAmount }
                val expense = monthOps.sumOf { it.expenseAmount }
                sb.append("| ${Dates.monthTitle(ym)} | ${Money.format(income)} | ${Money.format(expense)} | ${Money.format(income - expense)} |\n")
            }
            sb.append("\n")
        }

        // 5. Operations
        sb.append("## 5. Все операции за период\n\n")
        if (periodOps.isEmpty()) {
            sb.append("За выбранный период операций нет.\n\n")
        } else {
            sb.append("Всего операций: ${periodOps.size}.\n\n")
            periodOps.groupBy { YearMonth.from(it.date) }.toSortedMap().forEach { (ym, ops) ->
                sb.append("### ${Dates.monthTitle(ym)}\n\n")
                ops.forEach { op ->
                    sb.append("- ").append(operationLine(op, categoryNames)).append("\n")
                }
                sb.append("\n")
            }
        }

        // 6. Funds
        sb.append("## 6. Фонды\n\n")
        if (data.funds.isEmpty()) {
            sb.append("Фондов нет.\n\n")
        } else {
            val paidByRule = paidPayoutDatesByRule(data.operations)
            data.funds.sortedBy { it.id }.forEach { fund ->
                sb.append("### Фонд «${mdText(fund.name)}»\n\n")
                if (fund.note.isNotBlank()) sb.append("- Заметка: ${mdText(fund.note)}\n")
                sb.append("- Текущий баланс: **${Money.format(fund.balance)}**\n")
                val rules = data.payoutRules.filter { it.fundId == fund.id }.sortedBy { it.id }
                if (rules.isEmpty()) {
                    sb.append("- Правила выплат: нет (простая копилка без графика).\n")
                } else {
                    sb.append("- Правила выплат:\n")
                    rules.forEach { rule ->
                        sb.append("  - «${mdText(rule.title)}» — ${Money.format(rule.amount)}, первая дата ${Dates.format(rule.firstDueDate)}, повтор: ${rule.recurrence.label}")
                        rule.categoryId?.let { categoryNames[it] }?.let { sb.append(", категория: «${mdText(it)}»") }
                        sb.append("\n")
                    }
                    val occurrences = FundEngine.upcoming(rules.map { it.toSpec() }, paidByRule)
                    val plan = FundEngine.plan(fund.balance, occurrences, generatedAt)
                    plan.nearest?.let { nearest ->
                        sb.append("- Ближайшая выплата: «${mdText(nearest.rule.title)}» ${Money.format(nearest.rule.amount)} до ${Dates.format(nearest.dueDate)}\n")
                        if (plan.shortfall > 0L) {
                            sb.append("- Осталось накопить на ближайшую выплату: ${Money.format(plan.shortfall)}; откладывать ${Money.format(plan.monthlyNeed)}/мес (${plan.monthsLeft} мес.)\n")
                        } else {
                            sb.append("- На ближайшую выплату уже отложено достаточно.\n")
                        }
                    }
                }
                val fundOps = periodOps.filter { it.fundId == fund.id }
                if (fundOps.isEmpty()) {
                    sb.append("- Движения за период: нет.\n\n")
                } else {
                    sb.append("- Движения за период:\n")
                    fundOps.forEach { op ->
                        sb.append("  - ${movementLine(op, categoryNames)}\n")
                    }
                    sb.append("\n")
                }
            }
        }

        // 7. Savings jars
        sb.append("## 7. Копилки\n\n")
        if (data.savingsJars.isEmpty()) {
            sb.append("Копилок нет.\n\n")
        } else {
            data.savingsJars.sortedWith(compareBy<SavingsJarEntity> { it.archived }.thenBy { it.id }).forEach { jar ->
                val goals = data.savingsGoals.filter { it.jarId == jar.id }
                val plan = SavingsEngine.plan(jar, goals, data.operations, generatedAt)
                sb.append("### Копилка «${mdText(jar.name)}»\n\n")
                sb.append("- Статус: ${if (jar.archived) "в архиве" else "активна"}${if (plan.reached) ", цель достигнута" else ""}\n")
                if (jar.note.isNotBlank()) sb.append("- Заметка: ${mdText(jar.note)}\n")
                sb.append("- Цель: ${Money.format(plan.target)}; накоплено: **${Money.format(plan.balance)}** (${percent(plan.progress)})\n")
                if (plan.overTarget > 0L) sb.append("- Сверх цели: ${Money.format(plan.overTarget)}\n")
                else sb.append("- Осталось накопить: ${Money.format(plan.remaining)}\n")
                if (jar.monthlyAmount > 0L) {
                    sb.append("- Ежемесячный взнос: ${Money.format(jar.monthlyAmount)}; в этом месяце внесено ${Money.format(plan.depositedThisMonth)}\n")
                } else {
                    sb.append("- Ежемесячный взнос не задан.\n")
                }
                jar.targetDate?.let { date ->
                    sb.append("- Дата цели: ${Dates.format(date)}")
                    plan.requiredMonthly?.let { required ->
                        sb.append("; чтобы успеть, нужно ${Money.format(required)}/мес")
                    }
                    if (plan.goalDatePassed) sb.append(" (срок цели прошёл)")
                    sb.append("\n")
                }
                plan.forecastMonths?.let { months ->
                    sb.append("- Прогноз при текущем взносе: ещё $months мес., ориентировочно к ${Dates.format(plan.forecastDate!!)}\n")
                }
                if (goals.isEmpty()) {
                    sb.append("- Цели внутри копилки не заданы.\n")
                } else {
                    sb.append("- Цели внутри копилки (деньги распределяются автоматически пропорционально суммам целей):\n")
                    plan.goals.forEach { goal ->
                        sb.append("  - «${mdText(goal.name)}» — ${Money.format(goal.saved)} из ${Money.format(goal.target)} (${percent(goal.progress)}), ещё нужно ${Money.format(goal.remaining)}\n")
                    }
                    if (plan.unallocated > 0L) {
                        sb.append("  - Не распределено по целям: ${Money.format(plan.unallocated)}\n")
                    }
                }
                val jarOps = periodOps.filter { it.savingsJarId == jar.id }
                if (jarOps.isEmpty()) {
                    sb.append("- Операции за период: нет.\n\n")
                } else {
                    sb.append("- Операции за период:\n")
                    jarOps.forEach { op ->
                        sb.append("  - ${movementLine(op, categoryNames)}\n")
                    }
                    sb.append("\n")
                }
            }
        }

        // 8. Credits
        sb.append("## 8. Кредиты\n\n")
        if (data.credits.isEmpty()) {
            sb.append("Кредитов нет.\n\n")
        } else {
            data.credits.sortedBy { it.id }.forEach { credit ->
                appendCredit(sb, credit, data, start, end, generatedAt, categoryNames)
            }
        }

        // 9. Personal debts
        sb.append("## 9. Долги людям\n\n")
        if (data.personDebts.isEmpty()) {
            sb.append("Долгов людям нет.\n\n")
        } else {
            data.personDebts.sortedBy { it.id }.forEach { debt ->
                appendPersonDebt(sb, debt, data, start, end, generatedAt)
            }
        }

        // 10. Salary
        sb.append("## 10. Зарплата\n\n")
        val schedule = data.salarySchedule
        if (schedule == null) {
            sb.append("Расписание зарплаты не настроено.\n\n")
        } else {
            sb.append("- Ожидаемая сумма: ${Money.format(schedule.expectedAmount)}\n")
            sb.append("- День выплаты: ${schedule.dayOfMonth}-е число месяца\n")
            sb.append("- Автоматический вопрос о зарплате: ${if (schedule.enabled) "включён" else "выключен"}\n")
            val skipped = data.salarySkips.sortedBy { it.monthKey }.map { it.monthKey }
            sb.append("- Пропущенные месяцы: ${if (skipped.isEmpty()) "нет" else skipped.joinToString(", ")}\n")
            val salaryOps = periodOps.filter { it.salaryMonthKey != null }
            if (salaryOps.isEmpty()) {
                sb.append("- Подтверждённая зарплата за период: нет записей.\n\n")
            } else {
                sb.append("- Подтверждённая зарплата за период:\n")
                salaryOps.forEach { op ->
                    sb.append("  - ${Dates.format(op.date)} — ${Money.format(op.amount)}${noteSuffix(op.note)}\n")
                }
                sb.append("\n")
            }
        }

        return sb.toString().trimEnd() + "\n"
    }

    private fun appendCategoryTable(
        sb: StringBuilder,
        title: String,
        slices: List<CategorySlice>
    ) {
        sb.append("### $title\n\n")
        if (slices.isEmpty()) {
            sb.append("Нет данных за период.\n\n")
            return
        }
        sb.append("| Категория | Сумма | Доля |\n|---|---:|---:|\n")
        slices.forEach { slice ->
            sb.append("| ${mdCell(slice.name)} | ${Money.format(slice.amount)} | ${percent(slice.share)} |\n")
        }
        sb.append("\n")
    }

    private fun appendCredit(
        sb: StringBuilder,
        credit: CreditEntity,
        data: HistoryData,
        start: LocalDate,
        end: LocalDate,
        generatedAt: LocalDate,
        categoryNames: Map<Long, String>
    ) {
        val state = credit.toPlanState()
        val defaults = CreditEngine.paymentDefaults(state)
        val projection = CreditEngine.simulate(state)
        sb.append("### Кредит «${mdText(credit.name)}»\n\n")
        sb.append("- Статус: ${if (credit.closed) "закрыт${credit.closedDate?.let { " ${Dates.format(it)}" } ?: ""}" else "активен"}\n")
        sb.append("- Текущий остаток основного долга: **${Money.format(credit.balance)}**\n")
        val repaid = (credit.initialPrincipal - credit.balance).coerceAtLeast(0L)
        sb.append("- Первоначальный долг: ${Money.format(credit.initialPrincipal)}; погашено основного долга: ${Money.format(repaid)}\n")
        sb.append("- Ставка: ${Money.formatRate(credit.annualRateBp)} годовых\n")
        sb.append("- Обязательный платёж: ${Money.format(credit.mandatoryPayment)}; планируемый досрочный: ${Money.format(credit.plannedExtra)}\n")
        if (!credit.closed) {
            sb.append("- Ближайший платёж: ${Money.format(defaults.plannedTotal)} до ${Dates.format(defaults.dueDate)}\n")
            sb.append("- Плановая дата закрытия: ${state.plannedPayoffDate?.let { Dates.format(it) } ?: "—"}\n")
            projection?.let {
                sb.append("- Проценты за оставшийся срок по плану: ${Money.format(it.totalInterest)}; всего платежей: ${Money.format(it.totalPayments)}\n")
            }
        }
        sb.append("- Резерв на кредит: ${Money.format(credit.reserved)}\n")
        val payments = data.creditPayments
            .filter { it.creditId == credit.id && !it.paidDate.isBefore(start) && !it.paidDate.isAfter(end) }
            .sortedWith(compareBy<CreditPaymentEntity> { it.paidDate }.thenBy { it.id })
        if (payments.isEmpty()) {
            sb.append("- Платежи за период: нет.\n\n")
            return
        }
        sb.append("- Платежи за период:\n")
        payments.forEach { p ->
            val note = data.operations.firstOrNull { it.id == p.operationId }?.note.orEmpty()
            sb.append("  - ${Dates.format(p.paidDate)}: платёж ${Money.format(p.totalPaid)} ")
            sb.append("(обязательный ${Money.format(p.mandatoryPaid)}, проценты ${Money.format(p.interest)}, досрочно ${Money.format(p.earlyPaid)}, основной долг ${Money.format(p.principalPaid)}); ")
            sb.append("остаток после: ${Money.format(p.balanceAfter)}; из резерва: ${Money.format(p.reserveUsed)}; со свободных: ${Money.format(p.freePaid)}")
            sb.append(noteSuffix(note))
            sb.append("\n")
        }
        sb.append("\n")
    }

    private fun appendPersonDebt(
        sb: StringBuilder,
        debt: PersonDebtEntity,
        data: HistoryData,
        start: LocalDate,
        end: LocalDate,
        generatedAt: LocalDate
    ) {
        val projection = PersonDebtEngine.projection(debt.toState(), generatedAt)
        sb.append("### Долг: ${mdText(debt.personName)}\n\n")
        sb.append("- Направление: ${debt.direction.label}\n")
        sb.append("- Статус: ${if (debt.closed) "закрыт${debt.closedDate?.let { " ${Dates.format(it)}" } ?: ""}" else "активен"}\n")
        if (debt.note.isNotBlank()) sb.append("- Заметка: ${mdText(debt.note)}\n")
        sb.append("- Текущий остаток основного долга: **${Money.format(debt.principalBalance)}**\n")
        val repaid = (debt.initialPrincipal - debt.principalBalance).coerceAtLeast(0L)
        sb.append("- Первоначальный долг: ${Money.format(debt.initialPrincipal)}; погашено основного долга: ${Money.format(repaid)}\n")
        sb.append("- Ставка: ${Money.formatRate(debt.annualRateBp)} годовых; режим: ${debt.mode.label}\n")
        sb.append("- Начало: ${Dates.format(debt.startDate)}; ближайший платёж/срок: ${Dates.format(debt.nextPaymentDate)}; вернуть до: ${Dates.format(debt.endDate)}\n")
        sb.append("- Следующий платёж по графику: ${Money.format(projection.scheduledPayment)}; периодов осталось: ${projection.periodsRemaining}; проценты за оставшийся срок: ${Money.format(projection.totalInterest)}\n")
        sb.append("- Резерв на долг: ${Money.format(debt.reserved)}\n")
        val payments = data.personDebtPayments
            .filter { it.personDebtId == debt.id && !it.paidDate.isBefore(start) && !it.paidDate.isAfter(end) }
            .sortedWith(compareBy<PersonDebtPaymentEntity> { it.paidDate }.thenBy { it.id })
        if (payments.isEmpty()) {
            sb.append("- Платежи за период: нет.\n\n")
            return
        }
        sb.append("- Платежи за период:\n")
        payments.forEach { p ->
            val note = data.operations.firstOrNull { it.id == p.operationId }?.note.orEmpty()
            sb.append("  - ${Dates.format(p.paidDate)}: платёж ${Money.format(p.amount)} ")
            sb.append("(проценты ${Money.format(p.interestPart)}, основной долг ${Money.format(p.principalPart)}); ")
            sb.append("остаток после: ${Money.format(p.principalAfter)}; резерв использован: ${Money.format(p.reserveUsed)}")
            if (p.wasOverdue) sb.append("; платёж был просрочен")
            sb.append(noteSuffix(note))
            sb.append("\n")
        }
        sb.append("\n")
    }

    private fun operationLine(op: OperationEntity, categoryNames: Map<Long, String>): String {
        val parts = ArrayList<String>()
        parts += "**${Dates.format(op.date)}**"
        parts += kindLabel(op.kind)
        parts += "«${mdText(op.title)}»"
        op.categoryId?.let { categoryNames[it] }?.let { parts += "категория «${mdText(it)}»" }
        val amount = opAmountText(op)
        val relation = relationText(op)
        if (relation != null) parts += relation
        val note = noteSuffix(op.note)
        return parts.joinToString(" · ") + " — **$amount**" + note
    }

    private fun movementLine(op: OperationEntity, categoryNames: Map<Long, String>): String {
        val parts = ArrayList<String>()
        parts += Dates.format(op.date)
        parts += kindLabel(op.kind)
        op.categoryId?.let { categoryNames[it] }?.let { parts += "категория «${mdText(it)}»" }
        return parts.joinToString(" — ") + " — ${Money.format(op.amount)}" + noteSuffix(op.note)
    }

    private fun relationText(op: OperationEntity): String? {
        val parts = ArrayList<String>()
        if (op.salaryMonthKey != null) parts += "зарплата за ${op.salaryMonthKey}"
        if (op.payoutRuleId != null) parts += "выплата из фонда"
        if (op.creditPaymentId != null) parts += "платёж по кредиту"
        if (op.personDebtPaymentId != null) parts += "платёж по долгу"
        return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    private fun kindLabel(kind: OpKind): String = when (kind) {
        OpKind.INCOME -> "Доход"
        OpKind.EXPENSE -> "Расход"
        OpKind.RESERVE_IN -> "Перевод в фонд/резерв"
        OpKind.RESERVE_OUT -> "Возврат из фонда/резерва"
        OpKind.FUND_PAYOUT -> "Выплата из фонда"
        OpKind.CREDIT_PAYMENT -> "Платёж по кредиту"
        OpKind.PERSON_DEBT_PAYMENT -> "Платёж по долгу"
        OpKind.PERSON_DEBT_COLLECTION -> "Возврат долга"
        OpKind.LOAN_RECEIVED -> "Получено в долг"
        OpKind.LOAN_ISSUED -> "Выдано в долг"
        OpKind.ADJUSTMENT -> "Корректировка баланса"
        OpKind.SAVINGS_IN -> "Пополнение копилки"
        OpKind.SAVINGS_OUT -> "Возврат из копилки"
        OpKind.SAVINGS_PAYOUT -> "Трата из копилки"
    }

    private fun opAmountText(op: OperationEntity): String = when (op.kind) {
        OpKind.INCOME -> "+${Money.format(op.amount)}"
        OpKind.EXPENSE, OpKind.FUND_PAYOUT, OpKind.CREDIT_PAYMENT, OpKind.PERSON_DEBT_PAYMENT, OpKind.SAVINGS_PAYOUT ->
            "−${Money.format(op.amount)}"
        OpKind.LOAN_RECEIVED -> "+${Money.format(op.amount)} (получено в долг)"
        OpKind.LOAN_ISSUED -> "−${Money.format(op.amount)} (выдано в долг)"
        OpKind.PERSON_DEBT_COLLECTION -> buildString {
            append("+").append(Money.format(op.amount))
            if (op.incomeAmount > 0L) {
                append(" (в том числе проценты: +").append(Money.format(op.incomeAmount)).append(")")
            } else {
                append(" (возврат основного долга, не доход)")
            }
        }
        OpKind.RESERVE_IN, OpKind.RESERVE_OUT, OpKind.SAVINGS_IN, OpKind.SAVINGS_OUT ->
            "${Money.format(op.amount)} (перевод)"
        OpKind.ADJUSTMENT -> Money.formatWithSign(op.freeDelta)
    }

    private fun noteSuffix(note: String): String =
        if (note.isBlank()) "" else " — комментарий: «${mdText(note)}»"

    private fun mdText(value: String): String =
        value.trim().replace(Regex("\\s+"), " ").replace("|", "\\|")

    private fun mdCell(value: String): String = mdText(value)

    private fun percent(share: Float): String {
        val value = (share * 1000f).roundToInt() / 10.0
        return if (value % 1.0 == 0.0) "${value.toInt()}%" else value.toString().replace('.', ',') + "%"
    }
}
