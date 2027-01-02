@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.data.CreditEntity
import com.damir.budget.data.FundEntity
import com.damir.budget.data.PersonDebtEntity
import com.damir.budget.data.SavingsGoalEntity
import com.damir.budget.data.SavingsJarEntity
import com.damir.budget.domain.CreditEngine
import com.damir.budget.domain.Dates
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.FundEngine
import com.damir.budget.domain.FundPlan
import com.damir.budget.domain.Money
import com.damir.budget.domain.PersonDebtEngine
import com.damir.budget.domain.SavingsEngine
import com.damir.budget.domain.SavingsJarPlan
import com.damir.budget.domain.paidPayoutDatesByRule
import com.damir.budget.domain.toSpec
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.Badge
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.EmptyState
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.ProgressLine
import com.damir.budget.ui.components.ScreenHeader
import com.damir.budget.ui.components.SegmentedTabs
import com.damir.budget.ui.dialogs.CreditFormSheet
import com.damir.budget.ui.dialogs.FundEditSheet
import com.damir.budget.ui.dialogs.PersonDebtFormSheet
import com.damir.budget.ui.dialogs.SavingsJarEditSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun PlansScreen(
    vm: BudgetViewModel,
    onOpenFund: (Long) -> Unit,
    onOpenJar: (Long) -> Unit,
    onOpenCredit: (Long) -> Unit,
    onOpenPersonDebt: (Long) -> Unit
) {
    val funds by vm.funds.collectAsStateWithLifecycle()
    val savingsJars by vm.savingsJars.collectAsStateWithLifecycle()
    val savingsGoals by vm.savingsGoals.collectAsStateWithLifecycle()
    val payoutRules by vm.payoutRules.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val personDebts by vm.personDebts.collectAsStateWithLifecycle()
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val requestedTab by vm.plansTab.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(initialPage = requestedTab.coerceIn(0, 3), pageCount = { 4 })
    var tab by remember { mutableStateOf(requestedTab.coerceIn(0, 3)) }
    var showFundForm by remember { mutableStateOf(false) }
    var showJarForm by remember { mutableStateOf(false) }
    var showCreditForm by remember { mutableStateOf(false) }
    var showPersonForm by remember { mutableStateOf(false) }

    LaunchedEffect(requestedTab) {
        val target = requestedTab.coerceIn(0, 3)
        tab = target
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.distinctUntilChanged().collect { page ->
            tab = page
            vm.setPlansTab(page)
        }
    }

    val today = LocalDate.now()
    val paidByRule = remember(operations) { paidPayoutDatesByRule(operations) }
    val activeCredits = credits.filter { !it.closed }
    val closedCredits = credits.filter { it.closed }
    val payable = personDebts.filter { !it.closed && it.direction == DebtDirection.OWED_BY_ME }
    val receivable = personDebts.filter { !it.closed && it.direction == DebtDirection.OWED_TO_ME }
    val closedPerson = personDebts.filter { it.closed }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Планы", subtitle = "Фонды, копилка, кредиты и долги людям")
            SegmentedTabs(
                options = listOf("Фонды", "Копилка", "Кредиты", "Людям"),
                selectedIndex = tab,
                onSelect = { page ->
                    tab = page
                    vm.setPlansTab(page)
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("plans_pager"),
                beyondViewportPageCount = 1
            ) { page ->
                when (page) {
                    0 -> FundsPage(
                        funds = funds,
                        payoutRules = payoutRules,
                        paidByRule = paidByRule,
                        today = today,
                        onOpenFund = onOpenFund,
                        onCreateFund = { showFundForm = true }
                    )
                    1 -> JarsPage(
                        jars = savingsJars,
                        goals = savingsGoals,
                        operations = operations,
                        today = today,
                        onOpenJar = onOpenJar,
                        onCreateJar = { showJarForm = true }
                    )
                    2 -> CreditsPage(
                        activeCredits = activeCredits,
                        closedCredits = closedCredits,
                        today = today,
                        onOpenCredit = onOpenCredit,
                        onCreateCredit = { showCreditForm = true }
                    )
                    else -> PeoplePage(
                        payable = payable,
                        receivable = receivable,
                        closedPerson = closedPerson,
                        today = today,
                        onOpenPersonDebt = onOpenPersonDebt,
                        onCreateDebt = { showPersonForm = true }
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .size(58.dp)
                .clip(CircleShape)
                .clickable {
                    when (tab) {
                        0 -> showFundForm = true
                        1 -> showJarForm = true
                        2 -> showCreditForm = true
                        else -> showPersonForm = true
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = when (tab) {
                        0 -> "Добавить фонд"
                        1 -> "Добавить копилку"
                        2 -> "Добавить кредит"
                        else -> "Добавить долг"
                    },
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp, start = 12.dp, end = 12.dp)
        )
    }

    if (showFundForm) {
        FundEditSheet(
            fund = null,
            existingRules = emptyList(),
            categories = categories,
            onDismiss = { showFundForm = false },
            onSave = { name, note, payouts ->
                vm.io { vm.repo.createFund(name, note, payouts) }.map { }
            }
        )
    }

    if (showJarForm) {
        SavingsJarEditSheet(
            jar = null,
            existingGoals = emptyList(),
            onDismiss = { showJarForm = false },
            onSave = { name, note, target, monthly, targetDate, goals ->
                vm.io {
                    vm.repo.createSavingsJar(name, note, target, monthly, targetDate, goals)
                }.map { }
            }
        )
    }

    if (showCreditForm) {
        CreditFormSheet(
            existing = null,
            onDismiss = { showCreditForm = false },
            onSave = { name, balance, rateBp, mandatory, extra, nextDate, addToFree ->
                vm.io {
                    vm.repo.createCredit(
                        name = name, balance = balance, annualRateBp = rateBp,
                        mandatoryPayment = mandatory, plannedExtra = extra,
                        nextDueDate = nextDate, addToFree = addToFree, loanDate = today
                    )
                }.map { }
            }
        )
    }

    if (showPersonForm) {
        PersonDebtFormSheet(
            existing = null,
            initialDirection = DebtDirection.OWED_BY_ME,
            onDismiss = { showPersonForm = false },
            onSave = { name, note, principal, rateBp, mode, startDate, nextDate, endDate, moveMoney ->
                vm.io {
                    vm.repo.createPersonDebt(
                        personName = name, direction = DebtDirection.OWED_BY_ME, note = note,
                        principal = principal, annualRateBp = rateBp, mode = mode,
                        startDate = startDate, nextPaymentDate = nextDate, endDate = endDate,
                        moveMoney = moveMoney, movementDate = today
                    )
                }.map { }
            }
        )
    }
}

@Composable
private fun FundsPage(
    funds: List<FundEntity>,
    payoutRules: List<com.damir.budget.data.PayoutRuleEntity>,
    paidByRule: Map<Long, Set<LocalDate>>,
    today: LocalDate,
    onOpenFund: (Long) -> Unit,
    onCreateFund: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp)
    ) {
        if (funds.isEmpty()) {
            item {
                BudgetCard(contentPadding = PaddingValues(0.dp), modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        title = "Фонды и цели",
                        text = "Создайте фонд «Обучение» с выплатами в январе и августе или простую копилку. Приложение посчитает, сколько откладывать в месяц.",
                        actionLabel = "Создать фонд",
                        onAction = onCreateFund
                    )
                }
            }
        } else {
            items(funds, key = { "fund-${it.id}" }) { fund ->
                val rules = payoutRules.filter { it.fundId == fund.id }
                val plan = remember(fund.balance, rules, paidByRule, today) {
                    FundEngine.plan(
                        fund.balance,
                        FundEngine.upcoming(rules.map { it.toSpec() }, paidByRule),
                        today
                    )
                }
                FundListCard(
                    fund = fund,
                    plan = plan,
                    onClick = { onOpenFund(fund.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun JarsPage(
    jars: List<SavingsJarEntity>,
    goals: List<SavingsGoalEntity>,
    operations: List<com.damir.budget.data.OperationEntity>,
    today: LocalDate,
    onOpenJar: (Long) -> Unit,
    onCreateJar: () -> Unit
) {
    val active = jars.filter { !it.archived }
    val archived = jars.filter { it.archived }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp)
    ) {
        if (active.isEmpty() && archived.isEmpty()) {
            item {
                BudgetCard(contentPadding = PaddingValues(0.dp), modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        title = "Копилка с целями",
                        text = "Поставьте общую цель — например, 100 000 ₽ на отпуск, — укажите, сколько откладывать в месяц, и добавьте цели: билеты, жильё, еда, развлечения. Деньги распределятся между ними автоматически.",
                        actionLabel = "Создать копилку",
                        onAction = onCreateJar
                    )
                }
            }
        } else {
            if (active.isEmpty()) {
                item {
                    BudgetCard(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Активных копилок нет. Создайте новую или верните копилку из архива.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(active, key = { "jar-${it.id}" }) { jar ->
                val jarGoals = goals.filter { it.jarId == jar.id }
                val plan = remember(jar, jarGoals, operations, today) {
                    SavingsEngine.plan(jar, jarGoals, operations, today)
                }
                JarListCard(
                    jar = jar,
                    plan = plan,
                    onClick = { onOpenJar(jar.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                )
            }
            if (archived.isNotEmpty()) {
                item { GroupLabel("Архив") }
                items(archived, key = { "jar-archived-${it.id}" }) { jar ->
                    val jarGoals = goals.filter { it.jarId == jar.id }
                    val plan = remember(jar, jarGoals, operations, today) {
                        SavingsEngine.plan(jar, jarGoals, operations, today)
                    }
                    JarListCard(
                        jar = jar,
                        plan = plan,
                        onClick = { onOpenJar(jar.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun JarListCard(
    jar: SavingsJarEntity,
    plan: SavingsJarPlan,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BudgetCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(jar.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (jar.note.isNotBlank()) {
                    Text(
                        jar.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(Money.format(plan.balance), style = MaterialTheme.typography.titleMedium)
                Text(
                    "из ${Money.format(plan.target)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ProgressLine(progress = plan.progress)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${(plan.progress * 100f).roundToInt()}% · " + when {
                        plan.overTarget > 0L -> "сверх цели ${Money.format(plan.overTarget)}"
                        plan.remaining > 0L -> "осталось ${Money.format(plan.remaining)}"
                        else -> "цель достигнута"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (plan.reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (plan.reached) FontWeight.Medium else FontWeight.Normal
                )
                if (jar.monthlyAmount > 0L) {
                    Text(
                        "В месяц ${Money.format(jar.monthlyAmount)}" +
                            if (plan.depositedThisMonth > 0L) " · в этом месяце ${Money.format(plan.depositedThisMonth)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (jar.archived) {
                Badge("В архиве", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (plan.reached) {
                Badge("Цель достигнута")
            }
        }
    }
}

@Composable
private fun CreditsPage(
    activeCredits: List<CreditEntity>,
    closedCredits: List<CreditEntity>,
    today: LocalDate,
    onOpenCredit: (Long) -> Unit,
    onCreateCredit: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp)
    ) {
        if (activeCredits.isEmpty() && closedCredits.isEmpty()) {
            item {
                BudgetCard(contentPadding = PaddingValues(0.dp), modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        title = "Кредиты",
                        text = "Добавьте кредит: остаток, ставку, срок, обязательный и досрочный платёж. Приложение построит график, рассчитает дату закрытия и пересчитает взносы, если пропустить досрочный.",
                        actionLabel = "Добавить кредит",
                        onAction = onCreateCredit
                    )
                }
            }
        } else {
            if (activeCredits.isNotEmpty()) {
                items(activeCredits, key = { "credit-${it.id}" }) { credit ->
                    CreditListCard(
                        credit = credit,
                        today = today,
                        onClick = { onOpenCredit(credit.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    )
                }
            }
            if (closedCredits.isNotEmpty()) {
                item { GroupLabel("Закрытые кредиты") }
                items(closedCredits, key = { "credit-closed-${it.id}" }) { credit ->
                    ClosedDebtCard(
                        title = credit.name,
                        subtitle = "Кредит закрыт" + (credit.closedDate?.let { " · ${Dates.format(it)}" } ?: ""),
                        onClick = { onOpenCredit(credit.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PeoplePage(
    payable: List<PersonDebtEntity>,
    receivable: List<PersonDebtEntity>,
    closedPerson: List<PersonDebtEntity>,
    today: LocalDate,
    onOpenPersonDebt: (Long) -> Unit,
    onCreateDebt: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp)
    ) {
        if (payable.isEmpty() && receivable.isEmpty() && closedPerson.isEmpty()) {
            item {
                BudgetCard(contentPadding = PaddingValues(0.dp), modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        title = "Долги людям",
                        text = "Записывайте, сколько вы должны людям или сколько должны вам. Можно с процентами, графиком платежей или одним платежом в конце.",
                        actionLabel = "Добавить долг",
                        onAction = onCreateDebt
                    )
                }
            }
        } else {
            if (payable.isNotEmpty()) {
                item { GroupLabel("Я должен") }
                items(payable, key = { "person-${it.id}" }) { debt ->
                    PersonDebtListCard(
                        debt = debt, today = today,
                        onClick = { onOpenPersonDebt(debt.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    )
                }
            }
            if (receivable.isNotEmpty()) {
                item { GroupLabel("Мне должны") }
                items(receivable, key = { "person-${it.id}" }) { debt ->
                    PersonDebtListCard(
                        debt = debt, today = today,
                        onClick = { onOpenPersonDebt(debt.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    )
                }
            }
            if (closedPerson.isNotEmpty()) {
                item { GroupLabel("Закрытые долги") }
                items(closedPerson, key = { "person-closed-${it.id}" }) { debt ->
                    ClosedDebtCard(
                        title = debt.personName,
                        subtitle = "Долг закрыт" + (debt.closedDate?.let { " · ${Dates.format(it)}" } ?: ""),
                        onClick = { onOpenPersonDebt(debt.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun FundListCard(fund: FundEntity, plan: FundPlan, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BudgetCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(fund.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (fund.note.isNotBlank()) {
                    Text(
                        fund.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            MoneyText(Money.format(fund.balance), style = MaterialTheme.typography.titleMedium)
        }
        val nearest = plan.nearest
        if (nearest != null) {
            Spacer(Modifier.height(10.dp))
            ProgressLine(
                progress = plan.progress,
                color = if (plan.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "«${nearest.rule.title}» · ${Dates.format(nearest.dueDate)} · ${Money.format(nearest.rule.amount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        when {
                            plan.shortfall == 0L -> "Сумма уже отложена"
                            plan.monthsLeft <= 1 -> "Нужно ${Money.format(plan.shortfall)} ${if (plan.isOverdue) "срочно" else "до даты"}"
                            else -> "Откладывать ${Money.format(plan.monthlyNeed)}/мес · осталось ${Money.format(plan.shortfall)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (plan.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (plan.isOverdue) Badge("Просрочено", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                else if (plan.shortfall == 0L) Badge("Готово")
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
private fun CreditListCard(credit: CreditEntity, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val state = remember(credit.id, credit.balance, credit.plannedExtra, credit.paidPeriods) { credit.toPlanState() }
    val defaults = remember(state) { CreditEngine.paymentDefaults(state) }
    val overdue = defaults.dueDate.isBefore(today)
    val progress = if (credit.initialPrincipal > 0L) {
        ((credit.initialPrincipal - credit.balance).toFloat() / credit.initialPrincipal.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val percent = (progress * 100f).roundToInt()

    BudgetCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                credit.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (overdue) Badge("Просрочен", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            else Badge(if (credit.annualRateBp == 0L) "без процентов" else "${Money.formatRate(credit.annualRateBp)} годовых")
        }
        Spacer(Modifier.height(6.dp))
        Text("Остаток основного долга", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(Money.format(credit.balance), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(10.dp))
        ProgressLine(progress = progress)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(
                "Погашено $percent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (credit.reserved > 0L) {
                Text(
                    "Отложено ${Money.format(credit.reserved)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Ближайший платёж", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "${Money.format(defaults.plannedTotal)} · ${Dates.formatShort(defaults.dueDate)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Закрытие по плану", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    state.plannedPayoffDate?.let { Dates.format(it) } ?: "—",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            buildString {
                append("Обязательный ${Money.format(credit.mandatoryPayment)}")
                if (credit.plannedExtra > 0L) append(" + досрочный ${Money.format(credit.plannedExtra)}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PersonDebtListCard(debt: PersonDebtEntity, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val state = remember(debt.id, debt.principalBalance, debt.mode, debt.nextPaymentDate, debt.endDate) { debt.toState() }
    val projection = remember(state, today) { PersonDebtEngine.projection(state, today) }
    val overdue = projection.isOverdue
    val progress = if (debt.initialPrincipal > 0L) {
        ((debt.initialPrincipal - debt.principalBalance).toFloat() / debt.initialPrincipal.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val percent = (progress * 100f).roundToInt()
    val due = projection.nextDueDate
    val isOwedToMe = debt.direction == DebtDirection.OWED_TO_ME

    BudgetCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                debt.personName,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (overdue) Badge("Просрочен", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            else Badge(
                if (debt.annualRateBp == 0L) "без процентов" else "${Money.formatRate(debt.annualRateBp)} годовых",
                if (isOwedToMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                if (isOwedToMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (isOwedToMe) "Должны вам" else "Вы должны",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        MoneyText(Money.format(debt.principalBalance), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(10.dp))
        ProgressLine(progress = progress)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(
                "Погашено $percent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (debt.reserved > 0L) {
                Text(
                    "Отложено ${Money.format(debt.reserved)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (due != null) {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isOwedToMe) "Ждём возврат" else "Очередной платёж",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${Money.format(projection.scheduledPayment)} · ${Dates.formatShort(due)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Срок", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        Dates.format(debt.endDate),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                debt.mode.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ClosedDebtCard(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BudgetCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Badge("Закрыт", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
