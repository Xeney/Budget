@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.data.OpKind
import com.damir.budget.data.PlanAllocation
import com.damir.budget.domain.Dates
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.FundEngine
import com.damir.budget.domain.FundPlan
import com.damir.budget.domain.Money
import com.damir.budget.domain.OverviewEngine
import com.damir.budget.domain.PlanNeed
import com.damir.budget.domain.PlanNeedKind
import com.damir.budget.domain.paidPayoutDatesByRule
import com.damir.budget.domain.pendingSalaryForMonth
import com.damir.budget.domain.toSpec
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.Badge
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.ProgressLine
import com.damir.budget.ui.components.ScreenHeader
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SectionTitle
import com.damir.budget.ui.dialogs.AdjustBalanceDialog
import com.damir.budget.ui.dialogs.AmountInputSheet
import com.damir.budget.ui.dialogs.OperationSheet
import com.damir.budget.ui.dialogs.PlanAllocationSheet
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun OverviewScreen(
    vm: BudgetViewModel,
    onOpenSettings: () -> Unit,
    onOpenFund: (Long) -> Unit,
    onOpenJar: (Long) -> Unit,
    onOpenCredit: (Long) -> Unit,
    onOpenPersonDebt: (Long) -> Unit,
    onOpenPlans: (Int) -> Unit
) {
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val funds by vm.funds.collectAsStateWithLifecycle()
    val savingsJars by vm.savingsJars.collectAsStateWithLifecycle()
    val payoutRules by vm.payoutRules.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val personDebts by vm.personDebts.collectAsStateWithLifecycle()
    val freeBalance by vm.freeBalance.collectAsStateWithLifecycle()
    val totalReserved by vm.totalReserved.collectAsStateWithLifecycle()
    val totalMoney by vm.totalMoney.collectAsStateWithLifecycle()
    val salarySchedule by vm.salarySchedule.collectAsStateWithLifecycle()
    val salarySkips by vm.salarySkips.collectAsStateWithLifecycle()

    val today = LocalDate.now()
    val currentMonthKey = YearMonth.from(today).let { "%04d-%02d".format(it.year, it.monthValue) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var addSheetKind by remember { mutableStateOf<OpKind?>(null) }
    var showAdjust by remember { mutableStateOf(false) }
    var showPlanSheet by remember { mutableStateOf(false) }
    var showSalaryOtherAmount by remember { mutableStateOf(false) }
    var salarySnoozed by remember { mutableStateOf(false) }
    var salaryBusy by remember { mutableStateOf(false) }

    val pendingSalary = remember(salarySchedule, operations, salarySkips, today) {
        pendingSalaryForMonth(salarySchedule, operations, salarySkips, today)
    }
    val planNeeds = remember(today, funds, payoutRules, operations, credits, personDebts, savingsJars) {
        OverviewEngine.planNeeds(today, funds, payoutRules, operations, credits, personDebts, savingsJars)
    }
    val planTotal = planNeeds.sumOf { it.amount }
    val paidByRule = remember(operations) { paidPayoutDatesByRule(operations) }

    val activeCredits = credits.filter { !it.closed }
    val creditRemaining = activeCredits.sumOf { it.balance }
    val owedByMe = personDebts.filter { !it.closed && it.direction == DebtDirection.OWED_BY_ME }.sumOf { it.principalBalance }
    val owedToMe = personDebts.filter { !it.closed && it.direction == DebtDirection.OWED_TO_ME }.sumOf { it.principalBalance }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp)
        ) {
            item {
                ScreenHeader(
                    title = "Обзор",
                    subtitle = Dates.format(today),
                    actions = {
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                        }
                    }
                )
            }

            if (pendingSalary && !salarySnoozed && salarySchedule != null) {
                item {
                    PendingSalaryCard(
                        expected = salarySchedule!!.expectedAmount,
                        day = salarySchedule!!.dayOfMonth,
                        busy = salaryBusy,
                        onYes = {
                            salaryBusy = true
                            scope.launch {
                                val res = vm.io { vm.repo.confirmSalary(salarySchedule!!.expectedAmount, today) }
                                salaryBusy = false
                                res.onSuccess { showMessage("Зарплата добавлена в доходы") }
                                    .onFailure { showMessage(it.message ?: "Не удалось записать зарплату") }
                            }
                        },
                        onOther = { showSalaryOtherAmount = true },
                        onNotYet = { salarySnoozed = true },
                        onSkipMonth = {
                            scope.launch {
                                val res = vm.io { vm.repo.skipSalaryMonth(currentMonthKey) }
                                res.onFailure { showMessage(it.message ?: "Не удалось отложить вопрос") }
                            }
                        }
                    )
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                BalanceCard(
                    freeBalance = freeBalance,
                    totalReserved = totalReserved,
                    totalMoney = totalMoney,
                    onAdjust = { showAdjust = true }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickAction(
                        text = "Доход",
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.weight(1f),
                        onClick = { addSheetKind = OpKind.INCOME }
                    )
                    QuickAction(
                        text = "Расход",
                        icon = Icons.Rounded.Remove,
                        modifier = Modifier.weight(1f),
                        onClick = { addSheetKind = OpKind.EXPENSE }
                    )
                    QuickAction(
                        text = "Отложить",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (planNeeds.isNotEmpty()) {
                                showPlanSheet = true
                            } else {
                                scope.launch {
                                    val result = snackbar.showSnackbar(
                                        message = "На этот месяц обязательных взносов нет",
                                        actionLabel = "Открыть фонды"
                                    )
                                    if (result == SnackbarResult.ActionPerformed) onOpenPlans(0)
                                }
                            }
                        }
                    )
                }
            }

            if (operations.isEmpty()) {
                item {
                    BudgetCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text("Начните с текущего момента", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Укажите, сколько свободных денег у вас есть сейчас, или сразу добавьте доход. Начальный баланс не считается доходом.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton(
                            text = "Указать свободный остаток",
                            onClick = { showAdjust = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionTitle("На этот месяц")
                    if (planNeeds.isEmpty()) {
                        BudgetCard {
                            Text(
                                "Обязательных взносов и платежей на этот месяц нет.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                            planNeeds.forEachIndexed { index, need ->
                                PlanNeedRow(
                                    need = need,
                                    onClick = {
                                        when (need.kind) {
                                            PlanNeedKind.FUND -> onOpenFund(need.refId)
                                            PlanNeedKind.SAVINGS_JAR -> onOpenJar(need.refId)
                                            PlanNeedKind.CREDIT -> onOpenCredit(need.refId)
                                            PlanNeedKind.PERSON_DEBT -> onOpenPersonDebt(need.refId)
                                        }
                                    }
                                )
                                if (index != planNeeds.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Итого по плану", style = MaterialTheme.typography.titleSmall)
                                MoneyText(
                                    Money.format(planTotal),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton(
                            text = "Разложить по плану · ${Money.format(planTotal)}",
                            onClick = { showPlanSheet = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionTitle(
                        text = "Фонды",
                        trailing = {
                            TextButton(onClick = { onOpenPlans(0) }) { Text("Все фонды") }
                        }
                    )
                    if (funds.isEmpty()) {
                        BudgetCard(onClick = { onOpenPlans(0) }) {
                            Text("Фондов пока нет", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Создайте фонд «Обучение» с выплатами в январе и августе или простую копилку.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(funds.take(4), key = { "fund-${it.id}" }) { fund ->
                val fundRules = payoutRules.filter { it.fundId == fund.id }
                val plan: FundPlan = remember(fund.balance, fundRules, paidByRule, today) {
                    val occurrences = FundEngine.upcoming(fundRules.map { it.toSpec() }, paidByRule)
                    FundEngine.plan(fund.balance, occurrences, today)
                }
                FundOverviewCard(
                    name = fund.name,
                    note = fund.note,
                    balance = fund.balance,
                    plan = plan,
                    onClick = { onOpenFund(fund.id) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (funds.size > 4) {
                item {
                    TextButton(
                        onClick = { onOpenPlans(0) },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) { Text("Ещё ${funds.size - 4} фондов") }
                }
            }

            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionTitle(
                        text = "Долги",
                        trailing = {
                            TextButton(onClick = { onOpenPlans(2) }) { Text("Подробнее") }
                        }
                    )
                    BudgetCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                        DebtSummaryRow(
                            title = "Кредиты",
                            value = if (activeCredits.isEmpty()) "нет" else Money.format(creditRemaining),
                            subtitle = if (activeCredits.isEmpty()) "Нет активных кредитов" else "Остаток основного долга",
                            onClick = { onOpenPlans(2) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        DebtSummaryRow(
                            title = "Я должен людям",
                            value = if (owedByMe == 0L) "нет" else Money.format(owedByMe),
                            subtitle = "Личные долги, которые вы отдаёте",
                            onClick = { onOpenPlans(3) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        DebtSummaryRow(
                            title = "Мне должны",
                            value = if (owedToMe == 0L) "нет" else Money.format(owedToMe),
                            subtitle = "Деньги, которые вам вернут",
                            onClick = { onOpenPlans(3) }
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }

    addSheetKind?.let { kind ->
        OperationSheet(
            existing = null,
            initialKind = kind,
            categories = categories,
            onDismiss = { addSheetKind = null },
            onSave = { _, saveKind, amount, categoryId, date, note ->
                vm.io {
                    if (saveKind == OpKind.INCOME) vm.repo.addIncome(date, amount, categoryId, note)
                    else vm.repo.addExpense(date, amount, categoryId, note)
                }.map { }
            }
        )
    }

    if (showAdjust) {
        AdjustBalanceDialog(
            currentFree = freeBalance,
            onDismiss = { showAdjust = false },
            onSave = { target, note ->
                vm.io { vm.repo.adjustFreeBalance(target, note) }.map { }
            }
        )
    }

    if (showPlanSheet) {
        PlanAllocationSheet(
            needs = planNeeds,
            freeBalance = freeBalance,
            onDismiss = { showPlanSheet = false },
            onAllocate = { allocations ->
                vm.io {
                    vm.repo.allocatePlan(
                        allocations.map { PlanAllocation(it.kind, it.refId, it.amount) },
                        today
                    )
                }.map { }
            }
        )
    }

    if (showSalaryOtherAmount && salarySchedule != null) {
        AmountInputSheet(
            title = "Зарплата за этот месяц",
            label = "Фактически пришла сумма",
            confirmText = "Записать доход",
            hint = "Укажите точную сумму, которая пришла. Доход будет записан на дату зарплаты (${salarySchedule!!.dayOfMonth}-е число этого месяца).",
            initialAmount = salarySchedule!!.expectedAmount,
            onDismiss = { showSalaryOtherAmount = false },
            onConfirm = { amount ->
                vm.io { vm.repo.confirmSalary(amount, today, "Сумма подтверждена вручную") }
                    .onSuccess { showMessage("Зарплата добавлена в доходы") }
                    .map { }
            }
        )
    }
}

@Composable
private fun PendingSalaryCard(
    expected: Long,
    day: Int,
    busy: Boolean,
    onYes: () -> Unit,
    onOther: () -> Unit,
    onNotYet: () -> Unit,
    onSkipMonth: () -> Unit
) {
    BudgetCard(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        borderColor = Color.Transparent
    ) {
        Text(
            "Пришла зарплата?",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Ожидалось ${Money.format(expected)} · день выплаты $day-е число. До подтверждения доход не записывается.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !busy) { onYes() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Да, пришла", style = MaterialTheme.typography.labelLarge)
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.4f)),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOther() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Другая сумма", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onNotYet) {
                Text("Ещё нет", color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            TextButton(onClick = onSkipMonth) {
                Text("В этом месяце не жду", color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
    }
}

@Composable
private fun BalanceCard(
    freeBalance: Long,
    totalReserved: Long,
    totalMoney: Long,
    onAdjust: () -> Unit
) {
    BudgetCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = Color.Transparent,
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Свободно сейчас",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAdjust) {
                Text("Скорректировать", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        MoneyText(
            text = Money.format(freeBalance),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Отложено",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                )
                MoneyText(
                    Money.format(totalReserved),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Всего денег",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                )
                MoneyText(
                    Money.format(totalMoney),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun QuickAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.width(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(5.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun PlanNeedRow(need: PlanNeed, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(need.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                need.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        MoneyText(
            Money.format(need.amount),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun FundOverviewCard(
    name: String,
    note: String,
    balance: Long,
    plan: FundPlan,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BudgetCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note.isNotBlank()) {
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            MoneyText(Money.format(balance), style = MaterialTheme.typography.titleMedium)
        }
        val nearest = plan.nearest
        if (nearest != null) {
            Spacer(Modifier.height(8.dp))
            ProgressLine(
                progress = plan.progress,
                color = if (plan.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "«${nearest.rule.title}» · ${Dates.format(nearest.dueDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            plan.shortfall == 0L -> "Сумма к выплате уже отложена"
                            plan.monthsLeft <= 1 -> "Нужно ${Money.format(plan.shortfall)} ${if (plan.isOverdue) "срочно" else "до даты"}"
                            else -> "Нужно ${Money.format(plan.monthlyNeed)}/мес"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (plan.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (plan.isOverdue) Badge("Просрочено", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                if (plan.shortfall == 0L) Badge("Готово")
            }
        } else {
            Spacer(Modifier.height(4.dp))
            Text(
                "Копилка без графика выплат",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DebtSummaryRow(title: String, value: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        MoneyText(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = if (value == "нет") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
    }
}
