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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.OpKind
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.EmptyState
import com.damir.budget.ui.components.KeyValueRow
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.ScreenHeader
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SegmentedTabs
import com.damir.budget.ui.components.opKindTitle
import com.damir.budget.ui.dialogs.OperationSheet
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun OperationsScreen(
    vm: BudgetViewModel,
    onOpenFund: (Long) -> Unit,
    onOpenCredit: (Long) -> Unit,
    onOpenPersonDebt: (Long) -> Unit
) {
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var filter by remember { mutableStateOf(0) }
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
                    Text(
                        Dates.formatHeader(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 2.dp)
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
private fun OperationRow(
    op: OperationEntity,
    categories: List<CategoryEntity>,
    onClick: () -> Unit
) {
    val incomeLike = op.kind == OpKind.INCOME || op.kind == OpKind.PERSON_DEBT_COLLECTION
    val neutral = op.kind == OpKind.RESERVE_IN || op.kind == OpKind.RESERVE_OUT || op.kind == OpKind.ADJUSTMENT

    val icon = when {
        incomeLike -> Icons.Rounded.Add
        neutral -> Icons.Rounded.AccountBalanceWallet
        else -> Icons.Rounded.Remove
    }
    val iconContainer = if (incomeLike) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val iconTint = if (incomeLike) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant

    val amountText = when (op.kind) {
        OpKind.INCOME, OpKind.PERSON_DEBT_COLLECTION, OpKind.LOAN_RECEIVED -> "+" + Money.format(op.amount)
        OpKind.EXPENSE, OpKind.FUND_PAYOUT, OpKind.CREDIT_PAYMENT, OpKind.PERSON_DEBT_PAYMENT, OpKind.LOAN_ISSUED ->
            "−" + Money.format(op.amount)
        OpKind.RESERVE_IN, OpKind.RESERVE_OUT -> Money.format(op.amount)
        OpKind.ADJUSTMENT -> Money.formatWithSign(op.freeDelta)
    }
    val amountColor = when {
        incomeLike -> MaterialTheme.colorScheme.primary
        neutral -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }

    val categoryName = categories.firstOrNull { it.id == op.categoryId }?.name
    val subtitleParts = ArrayList<String>()
    if (categoryName != null && categoryName != op.title) subtitleParts += categoryName
    if (op.note.isNotBlank()) subtitleParts += op.note
    val subtitle = subtitleParts.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                op.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        MoneyText(amountText, style = MaterialTheme.typography.titleSmall, color = amountColor)
    }
}

@Composable
private fun OperationInfoSheet(
    op: OperationEntity,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onOpenLinked: () -> Unit,
    onDelete: () -> Unit
) {
    val categoryName = categories.firstOrNull { it.id == op.categoryId }?.name
    val linked = op.creditId != null || op.personDebtId != null || op.fundId != null
    val isDebtPayment = op.kind == OpKind.CREDIT_PAYMENT || op.kind == OpKind.PERSON_DEBT_PAYMENT ||
        op.kind == OpKind.PERSON_DEBT_COLLECTION
    val isLoan = op.kind == OpKind.LOAN_RECEIVED || op.kind == OpKind.LOAN_ISSUED
    val canDelete = op.kind == OpKind.FUND_PAYOUT || op.kind == OpKind.RESERVE_IN ||
        op.kind == OpKind.RESERVE_OUT || op.kind == OpKind.ADJUSTMENT

    AppBottomSheet(title = op.title, onDismiss = onDismiss) {
        Text(
            opKindTitle(op.kind),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(6.dp))
        MoneyText(
            Money.format(op.amount),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))

        KeyValueRow("Дата", Dates.format(op.date))
        if (categoryName != null) KeyValueRow("Категория", categoryName)
        if (op.note.isNotBlank()) KeyValueRow("Комментарий", op.note)

        if (isDebtPayment) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Это платёж по долгу. Чтобы отменить его, откройте карточку долга — отменить можно только последний платёж.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isLoan) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Операция связана с созданием долга. Удалить её можно только вместе с долгом, пока по нему не было платежей.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (linked) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = when {
                    op.creditId != null -> "Открыть карточку кредита"
                    op.personDebtId != null -> "Открыть карточку долга"
                    else -> "Открыть фонд"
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
