@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.SavingsGoalDraft
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.domain.SavingsEngine
import com.damir.budget.domain.SavingsJarPlan
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.Badge
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.EmptyState
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.OperationDetailsContent
import com.damir.budget.ui.components.OperationRow
import com.damir.budget.ui.components.ProgressLine
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SectionTitle
import com.damir.budget.ui.dialogs.SavingsDepositSheet
import com.damir.budget.ui.dialogs.SavingsJarEditSheet
import com.damir.budget.ui.dialogs.SavingsSpendSheet
import com.damir.budget.ui.dialogs.SavingsWithdrawSheet
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun JarDetailScreen(vm: BudgetViewModel, jarId: Long, onBack: () -> Unit) {
    val jars by vm.savingsJars.collectAsStateWithLifecycle()
    val goalsAll by vm.savingsGoals.collectAsStateWithLifecycle()
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val freeBalance by vm.freeBalance.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val today = LocalDate.now()

    val jar = jars.firstOrNull { it.id == jarId }
    var showEdit by remember { mutableStateOf(false) }
    var showDeposit by remember { mutableStateOf(false) }
    var depositInitial by remember { mutableStateOf<Long?>(null) }
    var showWithdraw by remember { mutableStateOf(false) }
    var showSpend by remember { mutableStateOf(false) }
    var infoOp by remember { mutableStateOf<OperationEntity?>(null) }
    var showDelete by remember { mutableStateOf(false) }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(jar?.name ?: "Копилка", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (jar != null) {
                        IconButton(onClick = { showEdit = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Изменить копилку")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                val res = vm.io { vm.repo.setSavingsJarArchived(jar.id, !jar.archived) }
                                res.onSuccess {
                                    showMessage(if (!jar.archived) "Копилка в архиве" else "Копилка возвращена")
                                }.onFailure { showMessage(it.message ?: "Не удалось изменить копилку") }
                            }
                        }) {
                            Icon(
                                if (jar.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                contentDescription = if (jar.archived) "Вернуть из архива" else "В архив",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showDelete = true }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить копилку",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (jar == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyState("Копилка не найдена", "Возможно, она была удалена или данные ещё загружаются.")
            }
            return@Scaffold
        }

        val goals = goalsAll.filter { it.jarId == jarId }
        val plan = remember(jar, goals, operations, today) {
            SavingsEngine.plan(jar, goals, operations, today)
        }
        val jarOps = remember(operations, jarId) {
            operations.filter { it.savingsJarId == jarId }
                .sortedWith(compareByDescending<OperationEntity> { it.date }.thenByDescending { it.id })
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)
        ) {
            item {
                JarHeroCard(
                    jarName = jar.name,
                    note = jar.note,
                    archived = jar.archived,
                    plan = plan,
                    onDeposit = { depositInitial = null; showDeposit = true },
                    onWithdraw = { showWithdraw = true },
                    onSpend = { showSpend = true }
                )
            }

            item {
                SectionTitle("План накоплений")
                MonthlyPlanCard(
                    jar = jar,
                    plan = plan,
                    onDepositPlan = { depositInitial = plan.monthlyRemaining; showDeposit = true },
                    onApplyRequired = { required ->
                        val drafts = goals.sortedWith(compareBy<com.damir.budget.data.SavingsGoalEntity> { it.orderIndex }.thenBy { it.id })
                            .map { SavingsGoalDraft(it.name, it.amount) }
                        scope.launch {
                            val res = vm.io {
                                vm.repo.updateSavingsJar(
                                    jar.id, jar.name, jar.note, jar.targetAmount, required,
                                    jar.targetDate, drafts
                                )
                            }
                            res.onSuccess { showMessage("Ежемесячный взнос обновлён: ${Money.format(required)}") }
                                .onFailure { showMessage(it.message ?: "Не удалось изменить взнос") }
                        }
                    }
                )
            }

            item {
                SectionTitle("Цели внутри копилки")
                GoalsCard(plan = plan, hasGoals = goals.isNotEmpty())
            }

            item {
                SectionTitle("История копилки")
                if (jarOps.isEmpty()) {
                    BudgetCard {
                        Text(
                            "Пока нет операций. Пополняйте копилку, возвращайте деньги на свободные или тратьте прямо из неё.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    BudgetCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                        jarOps.forEachIndexed { index, op ->
                            OperationRow(
                                op = op,
                                categories = categories,
                                onClick = { infoOp = op }
                            )
                            if (index != jarOps.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (jar != null && showEdit) {
        val goals = goalsAll.filter { it.jarId == jarId }
        SavingsJarEditSheet(
            jar = jar,
            existingGoals = goals,
            onDismiss = { showEdit = false },
            onSave = { name, note, target, monthly, targetDate, goalsDraft ->
                vm.io {
                    vm.repo.updateSavingsJar(jar.id, name, note, target, monthly, targetDate, goalsDraft)
                }.map { }
            }
        )
    }

    if (jar != null && showDeposit) {
        SavingsDepositSheet(
            jar = jar,
            freeBalance = freeBalance,
            initialAmount = depositInitial,
            title = if (depositInitial != null) "Отложить по плану" else "Отложить в копилку",
            onDismiss = { showDeposit = false; depositInitial = null },
            onConfirm = { amount, date, note ->
                vm.io { vm.repo.depositToSavingsJar(jar.id, amount, date, note) }.map { }
            }
        )
    }

    if (jar != null && showWithdraw) {
        SavingsWithdrawSheet(
            jar = jar,
            onDismiss = { showWithdraw = false },
            onConfirm = { amount, date, note ->
                vm.io { vm.repo.withdrawFromSavingsJar(jar.id, amount, date, note) }.map { }
            }
        )
    }

    if (jar != null && showSpend) {
        SavingsSpendSheet(
            jar = jar,
            categories = categories,
            onDismiss = { showSpend = false },
            onConfirm = { amount, categoryId, date, note ->
                vm.io { vm.repo.spendFromSavingsJar(jar.id, amount, categoryId, date, note) }.map { }
            }
        )
    }

    infoOp?.let { op ->
        AppBottomSheet(title = op.title, onDismiss = { infoOp = null }) {
            OperationDetailsContent(op = op, categories = categories)
        }
    }

    if (jar != null && showDelete) {
        ConfirmDialog(
            title = "Удалить копилку?",
            text = "Удалить можно только копилку без денег и без истории операций. Если в ней есть история, отправьте её в архив.",
            confirmText = "Удалить",
            onConfirm = {
                scope.launch {
                    val res = vm.io { vm.repo.deleteSavingsJar(jar.id) }
                    res.onSuccess { onBack() }.onFailure { showMessage(it.message ?: "Не удалось удалить копилку") }
                }
            },
            onDismiss = { showDelete = false }
        )
    }
}

@Composable
private fun JarHeroCard(
    jarName: String,
    note: String,
    archived: Boolean,
    plan: SavingsJarPlan,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onSpend: () -> Unit
) {
    BudgetCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = Color.Transparent,
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (archived) "В архиве" else "В копилке",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (plan.reached) {
                Badge(
                    "Цель достигнута",
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        MoneyText(
            Money.format(plan.balance),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        if (note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(Modifier.height(12.dp))
        ProgressLine(
            progress = plan.progress,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            track = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Цель ${Money.format(plan.target)} · ${(plan.progress * 100f).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (plan.remaining > 0L) {
                Text(
                    "Осталось ${Money.format(plan.remaining)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else if (plan.overTarget > 0L) {
                Text(
                    "Сверх цели ${Money.format(plan.overTarget)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!archived) {
                SecondaryButton(
                    text = "Отложить",
                    onClick = onDeposit,
                    modifier = Modifier.weight(1f)
                )
            }
            if (plan.balance > 0L) {
                SecondaryButton(
                    text = "Вернуть",
                    onClick = onWithdraw,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Потратить",
                    onClick = onSpend,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (archived) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Копилка в архиве: пополнение недоступно, но деньги можно вернуть на свободные или потратить.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun MonthlyPlanCard(
    jar: com.damir.budget.data.SavingsJarEntity,
    plan: SavingsJarPlan,
    onDepositPlan: () -> Unit,
    onApplyRequired: (Long) -> Unit
) {
    BudgetCard {
        if (jar.monthlyAmount > 0L) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "В этом месяце внесено",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${Money.format(plan.depositedThisMonth)} из ${Money.format(jar.monthlyAmount)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            Spacer(Modifier.height(6.dp))
            val monthlyProgress = if (jar.monthlyAmount > 0L) {
                (plan.depositedThisMonth.toFloat() / jar.monthlyAmount.toFloat()).coerceIn(0f, 1f)
            } else 0f
            ProgressLine(progress = monthlyProgress)
            Spacer(Modifier.height(6.dp))
            if (!jar.archived && plan.remaining > 0L && plan.monthlyRemaining > 0L) {
                SecondaryButton(
                    text = "Отложить по плану · ${Money.format(plan.monthlyRemaining)}",
                    onClick = onDepositPlan,
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (plan.remaining == 0L) {
                Text(
                    "Цель набрана — откладывать по плану больше не нужно.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (plan.monthlyRemaining == 0L) {
                Text(
                    "Взнос за этот месяц уже сделан.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Text(
                "Ежемесячный взнос не задан. Его можно указать в редактировании копилки — тогда она появится в «Разложить по плану».",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (plan.remaining > 0L) {
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    plan.forecastDate != null && plan.forecastMonths != null ->
                        "Осталось накопить ${Money.format(plan.remaining)}. При ${Money.format(jar.monthlyAmount)}/мес — ещё ${plan.forecastMonths} мес., ориентировочно к ${Dates.format(plan.forecastDate)}."
                    else -> "Осталось накопить ${Money.format(plan.remaining)}."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }

        jar.targetDate?.let { date ->
            Spacer(Modifier.height(8.dp))
            Text(
                "Дата цели: ${Dates.format(date)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            plan.requiredMonthly?.let { required ->
                Spacer(Modifier.height(4.dp))
                val status = when {
                    plan.goalDatePassed -> "Срок цели прошёл — нужно добрать ${Money.format(plan.remaining)}."
                    plan.onTrack == true -> "Чтобы успеть к дате, нужно ${Money.format(required)}/мес — вы уже откладываете ${Money.format(jar.monthlyAmount)}/мес, успеваете."
                    plan.onTrack == false -> "Чтобы успеть к дате, нужно ${Money.format(required)}/мес — сейчас взнос ${Money.format(jar.monthlyAmount)}/мес, не хватает ${Money.format((required - jar.monthlyAmount).coerceAtLeast(0L))}/мес."
                    else -> "Чтобы успеть к дате, нужно ${Money.format(required)}/мес."
                }
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (plan.goalDatePassed || plan.onTrack == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                if (!jar.archived && !plan.goalDatePassed && jar.monthlyAmount < required) {
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(
                        text = "Подставить ${Money.format(required)} в месяц",
                        onClick = { onApplyRequired(required) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalsCard(plan: SavingsJarPlan, hasGoals: Boolean) {
    BudgetCard {
        if (plan.goals.isEmpty()) {
            Text(
                "Цели не заданы — вся копилка идёт к общей цели. Добавьте цели в редактировании, чтобы видеть прогресс по каждой.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@BudgetCard
        }
        Text(
            "Деньги распределяются автоматически пропорционально суммам целей — изменить распределение нельзя.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        plan.goals.forEachIndexed { index, goal ->
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    goal.name,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${(goal.progress * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            ProgressLine(progress = goal.progress)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Накоплено ${Money.format(goal.saved)} из ${Money.format(goal.target)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (goal.remaining > 0L) "Ещё ${Money.format(goal.remaining)}" else "Готово",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = if (goal.remaining > 0L) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
                )
            }
            if (index != plan.goals.lastIndex) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
        }
        if (hasGoals && plan.unallocated > 0L) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Не распределено по целям: ${Money.format(plan.unallocated)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (plan.overTarget > 0L) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Сверх цели: ${Money.format(plan.overTarget)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
