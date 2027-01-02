@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.data.AppSettings
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.OpKind
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.domain.OperationDayTotals
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.EmptyState
import com.damir.budget.ui.components.OperationDetailsContent
import com.damir.budget.ui.components.OperationRow
import com.damir.budget.ui.components.ScreenHeader
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SegmentedTabs
import com.damir.budget.ui.dialogs.DailySumsFilterSheet
import com.damir.budget.ui.dialogs.OperationSheet
import com.damir.budget.ui.theme.minusAmountColor
import com.damir.budget.ui.theme.plusAmountColor
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun OperationsScreen(
    vm: BudgetViewModel,
    onOpenFund: (Long) -> Unit,
    onOpenCredit: (Long) -> Unit,
    onOpenPersonDebt: (Long) -> Unit,
    onOpenJar: (Long) -> Unit
) {
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var filter by remember { mutableStateOf(0) }
    var showSumFilter by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var editOp by remember { mutableStateOf<OperationEntity?>(null) }
    var infoOp by remember { mutableStateOf<OperationEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<OperationEntity?>(null) }

    val filtered = remember(operations, filter) {
        when (filter) {
            1 -> operations.filter { it.incomeAmount > 0L }
            2 -> operations.filter { it.expenseAmount > 0L }
            3 -> operations.filter { it.incomeAmount == 0L && it.expenseAmount == 0L }
            else -> operations
        }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { it.date }.toList().sortedByDescending { it.first }
    }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item { ScreenHeader(title = "Операции", subtitle = "Доходы, расходы, переводы и платежи") }
            item {
                SegmentedTabs(
                    options = listOf("Все", "Доходы", "Расходы", "Переводы"),
                    selectedIndex = filter,
                    onSelect = { filter = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showSumFilter = true },
                        modifier = Modifier.testTag("daily_sum_filter")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (settings.dailySumsCustomized) "Суммы за день · изменено"
                            else "Настроить суммы за день"
                        )
                    }
                }
            }

            if (grouped.isEmpty()) {
                item {
                    BudgetCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        EmptyState(
                            title = if (operations.isEmpty()) "Пока нет операций" else "В этом фильтре пусто",
                            text = if (operations.isEmpty()) {
                                "Добавьте доход или расход — свободный баланс и итоги посчитаются автоматически."
                            } else {
                                "Попробуйте выбрать другой фильтр."
                            },
                            actionLabel = if (operations.isEmpty()) "Добавить операцию" else null,
                            onAction = if (operations.isEmpty()) ({ showAdd = true }) else null
                        )
                    }
                }
            }

            grouped.forEach { (date, list) ->
                item(key = "header-$date") {
                    DayHeader(
                        date = date,
                        operations = list,
                        filter = filter,
                        settings = settings
                    )
                }
                items(count = list.size, key = { index -> list[index].id }) { index ->
                    val op = list[index]
                    OperationRow(
                        op = op,
                        categories = categories,
                        onClick = {
                            when (op.kind) {
                                OpKind.INCOME, OpKind.EXPENSE -> editOp = op
                                else -> infoOp = op
                            }
                        }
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
                .clickable { showAdd = true }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить операцию", modifier = Modifier.size(28.dp))
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        )
    }

    if (showSumFilter) {
        DailySumsFilterSheet(
            settings = settings,
            onToggleExpense = { kind, enabled ->
                val next = if (enabled) settings.dailyExpenseKinds + kind else settings.dailyExpenseKinds - kind
                vm.setDailyExpenseKinds(next)
            },
            onToggleIncome = { kind, enabled ->
                val next = if (enabled) settings.dailyIncomeKinds + kind else settings.dailyIncomeKinds - kind
                vm.setDailyIncomeKinds(next)
            },
            onReset = { vm.resetDailyKinds() },
            onDismiss = { showSumFilter = false }
        )
    }

    if (showAdd) {
        OperationSheet(
            existing = null,
            initialKind = OpKind.EXPENSE,
            categories = categories,
            onDismiss = { showAdd = false },
            onSave = { _, kind, amount, categoryId, date, note ->
                vm.io {
                    if (kind == OpKind.INCOME) vm.repo.addIncome(date, amount, categoryId, note)
                    else vm.repo.addExpense(date, amount, categoryId, note)
                }.map { }
            }
        )
    }

    editOp?.let { op ->
        OperationSheet(
            existing = op,
            initialKind = op.kind,
            categories = categories,
            onDismiss = { editOp = null },
            onSave = { opId, kind, amount, categoryId, date, note ->
                if (opId == null) Result.failure(IllegalArgumentException("Операция не найдена"))
                else vm.io { vm.repo.updateRegularOperation(opId, date, kind, amount, categoryId, note) }
            },
            onDelete = {
                vm.io {
                    vm.repo.deleteOperation(op.id)
                    scope.launch { snackbar.showSnackbar("Операция удалена") }
                }
            }
        )
    }

    infoOp?.let { op ->
        OperationInfoSheet(
            op = op,
            categories = categories,
            onDismiss = { infoOp = null },
            onOpenLinked = {
                infoOp = null
                when {
                    op.creditId != null -> onOpenCredit(op.creditId)
                    op.personDebtId != null -> onOpenPersonDebt(op.personDebtId)
                    op.fundId != null -> onOpenFund(op.fundId)
                    op.savingsJarId != null -> onOpenJar(op.savingsJarId)
                }
            },
            onDelete = {
                infoOp = null
                deleteCandidate = op
            }
        )
    }

    deleteCandidate?.let { op ->
        ConfirmDialog(
            title = "Удалить операцию?",
            text = when (op.kind) {
                OpKind.FUND_PAYOUT ->
                    "Выплата будет удалена, её сумма вернётся в фонд (или в свободные деньги, если фонд не покрывал её). Выплата снова станет неоплаченной."
                OpKind.RESERVE_IN, OpKind.RESERVE_OUT ->
                    "Перевод будет удалён, а резерв вернётся к состоянию до него."
                OpKind.SAVINGS_IN, OpKind.SAVINGS_OUT, OpKind.SAVINGS_PAYOUT ->
                    "Операция по копилке будет удалена, её баланс и итоги пересчитаются."
                else -> "Операция будет удалена, баланс и итоги пересчитаются."
            },
            onConfirm = {
                scope.launch {
                    val res = vm.io { vm.repo.deleteOperation(op.id) }
                    res.onSuccess { showMessage("Операция удалена") }
                        .onFailure { showMessage(it.message ?: "Не удалось удалить операцию") }
                }
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun DayHeader(
    date: LocalDate,
    operations: List<OperationEntity>,
    filter: Int,
    settings: AppSettings
) {
    val totals = remember(operations, settings.dailyExpenseKinds, settings.dailyIncomeKinds) {
        OperationDayTotals.totals(operations, settings.dailyExpenseKinds, settings.dailyIncomeKinds)
    }
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val minusColor = minusAmountColor()
    val plusColor = plusAmountColor()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            Dates.formatHeader(date),
            style = MaterialTheme.typography.labelLarge,
            color = neutral,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        when (filter) {
            0 -> Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (totals.expense > 0L) "−${Money.format(totals.expense)}" else "0 ₽",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (totals.expense > 0L) minusColor else neutral,
                    fontWeight = if (totals.expense > 0L) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.testTag("day_expense_$date")
                )
                if (totals.income > 0L) {
                    Text(
                        "+${Money.format(totals.income)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = plusColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.testTag("day_income_$date")
                    )
                }
            }
            1 -> Text(
                if (totals.income > 0L) "+${Money.format(totals.income)}" else "0 ₽",
                style = MaterialTheme.typography.labelLarge,
                color = if (totals.income > 0L) plusColor else neutral,
                fontWeight = if (totals.income > 0L) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier.testTag("day_income_$date")
            )
            2 -> Text(
                if (totals.expense > 0L) "−${Money.format(totals.expense)}" else "0 ₽",
                style = MaterialTheme.typography.labelLarge,
                color = if (totals.expense > 0L) minusColor else neutral,
                fontWeight = if (totals.expense > 0L) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier.testTag("day_expense_$date")
            )
            else -> Text(
                transferCountLabel(operations.size),
                style = MaterialTheme.typography.labelLarge,
                color = neutral,
                maxLines = 1,
                modifier = Modifier.testTag("day_transfers_$date")
            )
        }
    }
}

private fun transferCountLabel(count: Int): String {
    val word = when {
        count % 10 == 1 && count % 100 != 11 -> "перевод"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "перевода"
        else -> "переводов"
    }
    return "$count $word"
}

@Composable
private fun OperationInfoSheet(
    op: OperationEntity,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onOpenLinked: () -> Unit,
    onDelete: () -> Unit
) {
    val linked = op.creditId != null || op.personDebtId != null || op.fundId != null || op.savingsJarId != null
    val canDelete = op.kind == OpKind.FUND_PAYOUT || op.kind == OpKind.RESERVE_IN ||
        op.kind == OpKind.RESERVE_OUT || op.kind == OpKind.ADJUSTMENT ||
        op.kind == OpKind.SAVINGS_IN || op.kind == OpKind.SAVINGS_OUT || op.kind == OpKind.SAVINGS_PAYOUT

    AppBottomSheet(title = op.title, onDismiss = onDismiss) {
        OperationDetailsContent(op = op, categories = categories)
        if (linked) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = when {
                    op.creditId != null -> "Открыть карточку кредита"
                    op.personDebtId != null -> "Открыть карточку долга"
                    op.fundId != null -> "Открыть фонд"
                    else -> "Открыть копилку"
                },
                onClick = onOpenLinked,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (canDelete) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Удалить операцию",
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth(),
                contentColor = MaterialTheme.colorScheme.error
            )
        }
    }
}
