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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.damir.budget.data.OpKind
import com.damir.budget.domain.Dates
import com.damir.budget.domain.FundEngine
import com.damir.budget.domain.FundPlan
import com.damir.budget.domain.Money
import com.damir.budget.domain.PayoutOccurrence
import com.damir.budget.domain.Recurrence
import com.damir.budget.domain.paidPayoutDatesByRule
import com.damir.budget.domain.toSpec
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.Badge
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.EmptyState
import com.damir.budget.ui.components.KeyValueRow
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.ProgressLine
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SectionTitle
import com.damir.budget.ui.dialogs.AmountInputSheet
import com.damir.budget.ui.dialogs.FundEditSheet
import com.damir.budget.ui.dialogs.FundPayoutSheet
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun FundDetailScreen(vm: BudgetViewModel, fundId: Long, onBack: () -> Unit) {
    val funds by vm.funds.collectAsStateWithLifecycle()
    val payoutRules by vm.payoutRules.collectAsStateWithLifecycle()
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val freeBalance by vm.freeBalance.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val today = LocalDate.now()

    val fund = funds.firstOrNull { it.id == fundId }
    var showEdit by remember { mutableStateOf(false) }
    var showReserve by remember { mutableStateOf(false) }
    var showRelease by remember { mutableStateOf(false) }
    var payoutForSheet by remember { mutableStateOf<PayoutOccurrence?>(null) }
    var showPayoutSheet by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        fund?.name ?: "Фонд",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (fund != null) {
                        IconButton(onClick = { showEdit = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Изменить фонд")
                        }
                        IconButton(onClick = { showDelete = true }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить фонд",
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
        if (fund == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyState("Фонд не найден", "Возможно, он был удалён или данные ещё загружаются.")
            }
            return@Scaffold
        }

        val rules = payoutRules.filter { it.fundId == fundId }
        val paidByRule = remember(operations) { paidPayoutDatesByRule(operations) }
        val occurrences = remember(rules, paidByRule) {
            FundEngine.upcoming(rules.map { it.toSpec() }, paidByRule)
        }
        val plan = remember(fund.balance, occurrences, today) {
            FundEngine.plan(fund.balance, occurrences, today)
        }
        val fundOps = remember(operations, fundId) {
            operations.filter { it.fundId == fundId }.sortedWith(compareByDescending<com.damir.budget.data.OperationEntity> { it.date }.thenByDescending { it.id })
        }
        val categoriesById = remember(categories) { categories.associateBy { it.id } }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)
        ) {
            item {
                BudgetCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = Color.Transparent,
                    contentPadding = PaddingValues(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "В фонде",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    MoneyText(
                        Money.format(fund.balance),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (fund.note.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            fund.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton(
                            text = "Отложить",
                            onClick = { showReserve = true },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Вернуть",
                            onClick = { showRelease = true },
                            enabled = fund.balance > 0L,
                            modifier = Modifier.weight(1f)
                        )
                        if (occurrences.isNotEmpty()) {
                            SecondaryButton(
                                text = "Выплатить",
                                onClick = {
                                    payoutForSheet = occurrences.firstOrNull()
                                    showPayoutSheet = true
                                },
                                modifier = Modifier.weight(1f),
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                SectionTitle(if (rules.isEmpty()) "Копилка" else "План выплат")
                if (occurrences.isEmpty()) {
                    BudgetCard {
                        Text(
                            if (rules.isEmpty()) {
                                "У этого фонда нет графика выплат. Откладывайте деньги, когда удобно, и возвращайте их на свободные, если понадобятся."
                            } else {
                                "Все запланированные выплаты выполнены. Новые выплаты можно добавить в настройках фонда."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val nearest = plan.nearest
                    if (nearest != null) {
                        BudgetCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        nearest.rule.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Ближайшая выплата · ${Dates.format(nearest.dueDate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                MoneyText(Money.format(nearest.rule.amount), style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(10.dp))
                            ProgressLine(
                                progress = plan.progress,
                                color = if (plan.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(10.dp))
                            KeyValueRow("Уже отложено", Money.format(fund.balance))
                            KeyValueRow("Осталось накопить", Money.format(plan.shortfall))
                            KeyValueRow(
                                "Сколько откладывать",
                                when {
                                    plan.shortfall == 0L -> "Готово — сумма в фонде"
                                    plan.monthsLeft <= 1 -> "${Money.format(plan.monthlyNeed)} · ${if (plan.isOverdue) "просрочено" else "до даты"}"
                                    else -> "${Money.format(plan.monthlyNeed)}/мес · ${plan.monthsLeft} мес."
                                },
                                valueColor = if (plan.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                fontWeightBold = true
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Расчёт: (сумма выплаты − деньги в фонде) ÷ месяцы до выплаты. Если откладывать больше, излишек пойдёт в счёт следующих выплат.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    SectionTitle("Выплаты по правилам")
                    BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        occurrences.forEachIndexed { index, occ ->
                            val overdue = occ.dueDate.isBefore(today)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            occ.rule.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (overdue) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge("Просрочено", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                                        }
                                    }
                                    Text(
                                        "${Dates.format(occ.dueDate)} · ${occ.rule.recurrence.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    onClick = {
                                        payoutForSheet = occ
                                        showPayoutSheet = true
                                    }
                                ) { Text(Money.format(occ.rule.amount)) }
                            }
                            if (index != occurrences.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle("История фонда")
                if (fundOps.isEmpty()) {
                    BudgetCard {
                        Text(
                            "Операций с этим фондом ещё не было.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        fundOps.take(30).forEachIndexed { index, op ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        op.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val catName = op.categoryId?.let { categoriesById[it]?.name }
                                    val parts = listOfNotNull(
                                        Dates.format(op.date),
                                        catName,
                                        op.note.takeIf { it.isNotBlank() }
                                    )
                                    Text(
                                        parts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                MoneyText(
                                    if (op.reserveDelta > 0) "+${Money.format(op.reserveDelta)}" else "−${Money.format(-op.reserveDelta)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (op.reserveDelta > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (index != fundOps.take(30).lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                        if (fundOps.size > 30) {
                            Text(
                                "Показаны последние 30 операций",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showEdit) {
            FundEditSheet(
                fund = fund,
                existingRules = rules,
                categories = categories,
                onDismiss = { showEdit = false },
                onSave = { name, note, payouts ->
                    vm.io { vm.repo.updateFund(fundId, name, note, payouts) }.map { }
                }
            )
        }

        if (showReserve) {
            AmountInputSheet(
                title = "Отложить в фонд",
                label = "Сумма",
                confirmText = "Отложить",
                hint = "Свободно сейчас: ${Money.format(freeBalance)}. Перевод в фонд не считается расходом.",
                onDismiss = { showReserve = false },
                onConfirm = { amount ->
                    vm.io { vm.repo.reserveToFund(fundId, amount, today) }.map { }
                }
            )
        }

        if (showRelease) {
            AmountInputSheet(
                title = "Вернуть из фонда",
                label = "Сумма",
                confirmText = "Вернуть на свободные",
                hint = "В фонде: ${Money.format(fund.balance)}. Возврат не считается доходом.",
                initialAmount = null,
                onDismiss = { showRelease = false },
                onConfirm = { amount ->
                    vm.io { vm.repo.releaseFromFund(fundId, amount, today) }.map { }
                }
            )
        }

        if (showPayoutSheet) {
            FundPayoutSheet(
                occurrences = occurrences,
                initialOccurrence = payoutForSheet,
                fundBalance = fund.balance,
                categories = categories,
                onDismiss = { showPayoutSheet = false; payoutForSheet = null },
                onPay = { ruleId, dueDate, amount, paidDate, categoryId, note ->
                    vm.io {
                        vm.repo.payFundPayout(fundId, ruleId, dueDate, amount, paidDate, categoryId, note)
                    }.map { }
                }
            )
        }

        if (showDelete) {
            ConfirmDialog(
                title = "Удалить фонд?",
                text = "Фонд можно удалить, только если в нём нет денег и истории операций. Если в фонде есть правила выплат без операций, они тоже удалятся.",
                onConfirm = {
                    scope.launch {
                        val res = vm.io { vm.repo.deleteFund(fundId) }
                        res.onSuccess { onBack() }.onFailure { showMessage(it.message ?: "Не удалось удалить фонд") }
                    }
                },
                onDismiss = { showDelete = false }
            )
        }
    }
}
