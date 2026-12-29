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
import com.damir.budget.data.PersonDebtEntity
import com.damir.budget.data.PersonDebtPaymentEntity
import com.damir.budget.domain.Dates
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.Money
import com.damir.budget.domain.PersonDebtEngine
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.PersonDebtScheduleRow
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.Badge
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.EmptyState
import com.damir.budget.ui.components.KeyValueRow
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.ProgressLine
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SectionTitle
import com.damir.budget.ui.dialogs.AmountInputSheet
import com.damir.budget.ui.dialogs.PersonDebtFormSheet
import com.damir.budget.ui.dialogs.PersonDebtPaySheet
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun PersonDebtDetailScreen(vm: BudgetViewModel, debtId: Long, onBack: () -> Unit) {
    val allDebts by vm.personDebts.collectAsStateWithLifecycle()
    val allPayments by vm.personDebtPayments.collectAsStateWithLifecycle()
    val freeBalance by vm.freeBalance.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val today = LocalDate.now()

    val debt = allDebts.firstOrNull { it.id == debtId }
    val payments = remember(allPayments, debtId) {
        allPayments.filter { it.personDebtId == debtId }.sortedByDescending { it.id }
    }

    var showEdit by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(false) }
    var showReserve by remember { mutableStateOf(false) }
    var showRelease by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var cancelPaymentId by remember { mutableStateOf<Long?>(null) }
    var visibleSchedule by remember(debtId) { mutableStateOf(12) }
    var historyLimit by remember(debtId) { mutableStateOf(12) }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(debt?.personName ?: "Долг", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (debt != null && !debt.closed) {
                        IconButton(onClick = { showEdit = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Изменить долг")
                        }
                        if (payments.isEmpty()) {
                            IconButton(onClick = { showDelete = true }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить долг",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (debt == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyState("Долг не найден", "Возможно, он был удалён или данные ещё загружаются.")
            }
            return@Scaffold
        }

        val state = remember(
            debt.id, debt.principalBalance, debt.annualRateBp, debt.mode,
            debt.startDate, debt.nextPaymentDate, debt.endDate, debt.paymentDay
        ) { debt.toState() }
        val projection = remember(state, today, debt.closed) {
            if (debt.closed) null else PersonDebtEngine.projection(state, today)
        }
        val lastPayment = payments.firstOrNull()
        val canCancelLast = lastPayment != null && debt.lastTermsChangeAt <= lastPayment.createdAt
        val isPay = debt.direction == DebtDirection.OWED_BY_ME
        val isAtEnd = debt.mode == PersonDebtMode.AT_END
        val overdue = projection?.isOverdue == true

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp)
        ) {
            if (debt.closed) {
                item {
                    BudgetCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = Color.Transparent,
                        contentPadding = PaddingValues(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Долг закрыт",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        MoneyText("0 ₽", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(8.dp))
                        KeyValueRow("Закрыт", debt.closedDate?.let { Dates.format(it) } ?: "—")
                        KeyValueRow(if (isPay) "Всего выплачено" else "Всего получено", Money.format(payments.sumOf { it.amount }))
                        KeyValueRow(if (isPay) "Из них проценты" else "Из них проценты (доход)", Money.format(payments.sumOf { it.interestPart }))
                        KeyValueRow("Платежей", payments.size.toString())
                    }
                }
            } else if (projection != null) {
                item {
                    BudgetCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = Color.Transparent,
                        contentPadding = PaddingValues(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isPay) "Вы должны" else "Вам должны",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (overdue) {
                                Badge("Просрочен", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                            } else {
                                Badge(
                                    if (debt.annualRateBp == 0L) "без процентов" else "${Money.formatRate(debt.annualRateBp)} годовых",
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        MoneyText(
                            Money.format(debt.principalBalance),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "остаток основного долга",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                        val progress = if (debt.initialPrincipal > 0L) {
                            ((debt.initialPrincipal - debt.principalBalance).toFloat() / debt.initialPrincipal.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Spacer(Modifier.height(8.dp))
                        ProgressLine(
                            progress = progress,
                            color = MaterialTheme.colorScheme.primary,
                            track = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Погашено ${(progress * 100f).roundToInt()}% основного долга",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                        Spacer(Modifier.height(6.dp))

                        KeyValueRow("Как платить", debt.mode.label)
                        if (debt.mode != PersonDebtMode.AT_END && projection.nextDueDate != null) {
                            KeyValueRow(
                                "Ближайший платёж",
                                "${Money.format(projection.scheduledPayment)} · до ${Dates.formatShort(projection.nextDueDate)}",
                                valueColor = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeightBold = true
                            )
                        } else if (debt.mode == PersonDebtMode.AT_END) {
                            KeyValueRow(
                                "Погасить до",
                                Dates.format(debt.endDate),
                                valueColor = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeightBold = true
                            )
                            KeyValueRow(
                                "Платёж при погашении в срок",
                                Money.format(projection.scheduledPayment),
                                fontWeightBold = true
                            )
                        }
                        if (debt.mode != PersonDebtMode.AT_END) {
                            KeyValueRow("Вернуть до", Dates.format(debt.endDate))
                        }
                        KeyValueRow(
                            if (isPay) "Проценты за срок" else "Проценты к получению",
                            Money.format(projection.totalInterest)
                        )
                        KeyValueRow(
                            if (isPay) "Всего выплатить" else "Всего вернут",
                            Money.format(projection.totalPayments),
                            fontWeightBold = true
                        )
                        if (debt.note.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Как платить / договорённости: ${debt.note}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        if (overdue && debt.mode == PersonDebtMode.AT_END) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Срок уже прошёл. При погашении сегодня проценты пересчитаются по дням до даты платежа.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (overdue && debt.mode != PersonDebtMode.AT_END) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Платёж просрочен. Если внести меньше полной суммы, остаток станет просроченным и проценты продолжат начисляться за каждый месяц.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.height(12.dp))

                        val payoffToday = if (isAtEnd) PersonDebtEngine.payoffAt(state, today) else projection.scheduledPayment
                        PrimaryButton(
                            text = when {
                                isAtEnd && isPay -> "Погасить долг · ${Money.format(payoffToday)}"
                                isAtEnd && !isPay -> "Записать возврат · ${Money.format(payoffToday)}"
                                isPay -> "Оплатить ${Money.format(payoffToday)}"
                                else -> "Получить ${Money.format(payoffToday)}"
                            },
                            onClick = { showPay = true }
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (debt.mode == PersonDebtMode.AT_END) {
                                "Можно погасить досрочно: проценты считаются по дням до даты платежа, поэтому сумма изменится."
                            } else {
                                "Можно внести другую сумму: недоплата увеличит следующие платежи, переплата уменьшит их. Срок возврата сохранится, пока позволяет последний платёж."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }

                if (isPay) {
                    item {
                        Spacer(Modifier.height(10.dp))
                        BudgetCard(contentPadding = PaddingValues(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Отложено на этот долг",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MoneyText(
                                        Money.format(debt.reserved),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (debt.reserved > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Свободно", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(Money.format(freeBalance), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                SecondaryButton(
                                    text = "Отложить",
                                    onClick = { showReserve = true },
                                    modifier = Modifier.weight(1f)
                                )
                                SecondaryButton(
                                    text = "Вернуть",
                                    onClick = { showRelease = true },
                                    enabled = debt.reserved > 0L,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Резерв — не расход и он не уменьшает долг. При оплате он автоматически пойдёт в счёт платежа.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    SectionTitle("График платежей")
                    val rows = projection.rows
                    val shown = rows.take(visibleSchedule)
                    BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        shown.forEachIndexed { index, row ->
                            DebtScheduleRowView(row)
                            if (index != shown.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                        }
                        if (rows.size > visibleSchedule) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            TextButton(
                                onClick = { visibleSchedule = minOf(rows.size, visibleSchedule + 12) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Показать ещё ${minOf(12, rows.size - visibleSchedule)} из ${rows.size - visibleSchedule}")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isPay) {
                            "По графику осталось выплатить ${Money.format(projection.totalPayments)}, из них проценты ${Money.format(projection.totalInterest)}. Срок возврата — ${Dates.format(debt.endDate)}."
                        } else {
                            "По графику вам должны вернуть ${Money.format(projection.totalPayments)}, из них проценты ${Money.format(projection.totalInterest)}. Срок возврата — ${Dates.format(debt.endDate)}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            item {
                SectionTitle("История платежей")
                if (payments.isEmpty()) {
                    BudgetCard {
                        Text(
                            "Платежей ещё не было. После первого платежа здесь появится история и возможность отменить последний платёж.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (payments.isNotEmpty()) {
                item {
                    val shownPayments = payments.take(historyLimit)
                    BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        shownPayments.forEachIndexed { index, payment ->
                            DebtPaymentHistoryRow(
                                payment = payment,
                                isPay = isPay,
                                isLastPayment = payment.id == lastPayment?.id && canCancelLast,
                                onCancel = { cancelPaymentId = payment.id }
                            )
                            if (index != shownPayments.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                        }
                        if (payments.size > historyLimit) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            TextButton(
                                onClick = { historyLimit += 12 },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Показать ещё платежи") }
                        }
                    }
                }
            }
        }

        if (showEdit) {
            PersonDebtFormSheet(
                existing = debt,
                initialDirection = debt.direction,
                onDismiss = { showEdit = false },
                onSave = { name, note, principal, rateBp, mode, startDate, nextDate, endDate, _ ->
                    vm.io {
                        vm.repo.editPersonDebt(
                            debtId, name, note, principal, rateBp, mode, startDate, nextDate, endDate
                        )
                    }.map { }
                }
            )
        }

        if (showPay) {
            PersonDebtPaySheet(
                debt = debt,
                onDismiss = { showPay = false },
                onPay = { amount, paidDate ->
                    vm.io { vm.repo.payPersonDebt(debtId, amount, paidDate) }
                        .map { p ->
                            val message = when {
                                p.closed && isPay -> "Долг закрыт"
                                p.closed && !isPay -> "Долг закрыт: возврат записан"
                                isPay -> "Платёж записан"
                                else -> "Возврат записан"
                            }
                            showMessage(message)
                        }
                }
            )
        }

        if (showReserve) {
            AmountInputSheet(
                title = "Отложить на долг",
                label = "Сумма",
                confirmText = "Отложить",
                hint = "Свободно сейчас: ${Money.format(freeBalance)}. Это не расход: деньги резервируются под платёж.",
                onDismiss = { showReserve = false },
                onConfirm = { amount ->
                    vm.io { vm.repo.reserveToPersonDebt(debtId, amount, today) }.map { }
                }
            )
        }

        if (showRelease) {
            AmountInputSheet(
                title = "Вернуть резерв с долга",
                label = "Сумма",
                confirmText = "Вернуть на свободные",
                hint = "Отложено на долг: ${Money.format(debt.reserved)}. Возврат не считается доходом.",
                initialAmount = debt.reserved,
                onDismiss = { showRelease = false },
                onConfirm = { amount ->
                    vm.io { vm.repo.releaseFromPersonDebt(debtId, amount, today) }.map { }
                }
            )
        }

        if (showDelete) {
            ConfirmDialog(
                title = "Удалить долг?",
                text = "Долг можно удалить, только если по нему ещё не было платежей и на нём не отложены деньги. Если при создании долга деньги добавлялись в свободные или списывались из них, это движение тоже отменится.",
                onConfirm = {
                    scope.launch {
                        val res = vm.io { vm.repo.deletePersonDebt(debtId) }
                        res.onSuccess { onBack() }.onFailure { showMessage(it.message ?: "Не удалось удалить долг") }
                    }
                },
                onDismiss = { showDelete = false }
            )
        }

        val cancelId = cancelPaymentId
        if (cancelId != null) {
            ConfirmDialog(
                title = "Отменить последний платёж?",
                text = "Платёж будет удалён из истории и из доходов/расходов, а остаток долга и график вернутся к состоянию до платежа. Отменять можно только последний платёж и только если после него не менялись условия долга.",
                confirmText = "Отменить платёж",
                dismissText = "Не отменять",
                onConfirm = {
                    scope.launch {
                        val res = vm.io { vm.repo.cancelLastPersonDebtPayment(debtId, cancelId) }
                        res.onSuccess { showMessage("Платёж отменён, долг восстановлен") }
                            .onFailure { showMessage(it.message ?: "Не удалось отменить платёж") }
                    }
                    cancelPaymentId = null
                },
                onDismiss = { cancelPaymentId = null }
            )
        }
    }
}

@Composable
private fun DebtScheduleRowView(row: PersonDebtScheduleRow) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Платёж №${row.periodNumber} · ${Dates.format(row.dueDate)}",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            MoneyText(Money.format(row.payment), style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "проценты ${Money.format(row.interest)} · долг ${Money.format(row.principal)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (row.isFinal) {
                Badge("Закрытие")
            } else {
                Text(
                    "остаток ${Money.format(row.balanceAfter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DebtPaymentHistoryRow(
    payment: PersonDebtPaymentEntity,
    isPay: Boolean,
    isLastPayment: Boolean,
    onCancel: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    (if (isPay) "Оплата от " else "Возврат от ") + Dates.format(payment.paidDate),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "за период до ${Dates.format(payment.dueDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            MoneyText(
                (if (isPay) "−" else "+") + Money.format(payment.amount),
                style = MaterialTheme.typography.titleSmall,
                color = if (isPay) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "проценты ${Money.format(payment.interestPart)} · основной долг ${Money.format(payment.principalPart)}" +
                if (payment.reserveUsed > 0L) " · из отложенного ${Money.format(payment.reserveUsed)}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (payment.closed) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Этим платежом долг закрыт.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (payment.wasOverdue && !payment.closed) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Платёж был внесён с просрочкой.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isLastPayment) {
            TextButton(
                onClick = onCancel,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
            ) {
                Text("Отменить последний платёж", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
