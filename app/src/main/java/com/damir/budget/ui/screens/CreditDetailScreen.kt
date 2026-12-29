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
import com.damir.budget.data.CreditEntity
import com.damir.budget.data.CreditPaymentEntity
import com.damir.budget.domain.CreditEngine
import com.damir.budget.domain.CreditScheduleRow
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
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
import com.damir.budget.ui.dialogs.CreditFormSheet
import com.damir.budget.ui.dialogs.CreditPaySheet
import com.damir.budget.ui.dialogs.CreditTargetDateSheet
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun CreditDetailScreen(vm: BudgetViewModel, creditId: Long, onBack: () -> Unit) {
    val credits by vm.credits.collectAsStateWithLifecycle()
    val allPayments by vm.creditPayments.collectAsStateWithLifecycle()
    val freeBalance by vm.freeBalance.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val today = LocalDate.now()

    val credit = credits.firstOrNull { it.id == creditId }
    val payments = remember(allPayments, creditId) {
        allPayments.filter { it.creditId == creditId }.sortedByDescending { it.id }
    }

    var showEditTerms by remember { mutableStateOf(false) }
    var showTargetDate by remember { mutableStateOf(false) }
    var showExtra by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(false) }
    var payPreset by remember { mutableStateOf<Long?>(null) }
    var showReserve by remember { mutableStateOf(false) }
    var showRelease by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var cancelPaymentId by remember { mutableStateOf<Long?>(null) }
    var visibleSchedule by remember(creditId) { mutableStateOf(12) }
    var historyLimit by remember(creditId) { mutableStateOf(12) }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(credit?.name ?: "Кредит", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (credit != null && !credit.closed) {
                        IconButton(onClick = { showEditTerms = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Изменить условия")
                        }
                        if (payments.isEmpty()) {
                            IconButton(onClick = { showDelete = true }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить кредит",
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
        if (credit == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyState("Кредит не найден", "Возможно, он был удалён или данные ещё загружаются.")
            }
            return@Scaffold
        }

        val state = remember(credit.id, credit.balance, credit.plannedExtra, credit.paidPeriods, credit.anchorDate, credit.targetPeriods) {
            credit.toPlanState()
        }
        val defaults = remember(state) { if (credit.closed) null else CreditEngine.paymentDefaults(state) }
        val projection = remember(state, credit.closed) { if (credit.closed) null else CreditEngine.simulate(state) }
        val overdue = defaults != null && defaults.dueDate.isBefore(today)
        val lastPayment = payments.firstOrNull()
        val canCancelLast = lastPayment != null && credit.lastTermsChangeAt <= lastPayment.createdAt

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp)
        ) {
            if (credit.closed) {
                item {
                    BudgetCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = Color.Transparent,
                        contentPadding = PaddingValues(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Кредит закрыт",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        MoneyText("0 ₽", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(8.dp))
                        KeyValueRow("Дата закрытия", credit.closedDate?.let { Dates.format(it) } ?: "—")
                        KeyValueRow("Всего выплачено", Money.format(payments.sumOf { it.totalPaid }))
                        KeyValueRow("Из них проценты", Money.format(payments.sumOf { it.interest }))
                        if (payments.any { it.earlyPaid > 0L }) {
                            KeyValueRow("Досрочно погашено", Money.format(payments.sumOf { it.earlyPaid }))
                        }
                        KeyValueRow("Платежей", payments.size.toString())
                    }
                }
            } else if (defaults != null && projection != null) {
                item {
                    BudgetCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = Color.Transparent,
                        contentPadding = PaddingValues(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Остаток основного долга",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (overdue) {
                                Badge("Просрочен", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                            } else {
                                Badge(
                                    if (credit.annualRateBp == 0L) "без процентов" else "${Money.formatRate(credit.annualRateBp)} годовых",
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        MoneyText(
                            Money.format(credit.balance),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val progress = if (credit.initialPrincipal > 0L) {
                            ((credit.initialPrincipal - credit.balance).toFloat() / credit.initialPrincipal.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Spacer(Modifier.height(8.dp))
                        ProgressLine(progress = progress, color = MaterialTheme.colorScheme.primary, track = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Погашено ${(progress * 100f).roundToInt()}% основного долга",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                        Spacer(Modifier.height(6.dp))
                        KeyValueRow(
                            "Ближайший платёж",
                            "${Money.format(defaults.plannedTotal)} · до ${Dates.formatShort(defaults.dueDate)}",
                            valueColor = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeightBold = true
                        )
                        KeyValueRow("Обязательный платёж", Money.format(credit.mandatoryPayment))
                        KeyValueRow(
                            "Досрочный по плану",
                            if (credit.plannedExtra > 0L) "${Money.format(credit.plannedExtra)}/мес" else "нет"
                        )
                        KeyValueRow(
                            "Закрытие по плану",
                            "${Dates.format(projection.payoffDate)} · ${projection.periods} мес.",
                            valueColor = MaterialTheme.colorScheme.primary,
                            fontWeightBold = true
                        )
                        KeyValueRow("Проценты за срок", Money.format(projection.totalInterest))
                        Spacer(Modifier.height(12.dp))

                        PrimaryButton(
                            text = "Оплатить ${Money.format(defaults.plannedTotal)}",
                            onClick = {
                                payPreset = null
                                showPay = true
                            }
                        )
                        if (credit.plannedExtra > 0L) {
                            Spacer(Modifier.height(8.dp))
                            SecondaryButton(
                                text = "Пропустить досрочный в этом месяце",
                                onClick = {
                                    payPreset = 0L
                                    showPay = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                contentColor = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SecondaryButton(
                                text = "Закрыть к дате",
                                onClick = { showTargetDate = true },
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryButton(
                                text = if (credit.plannedExtra > 0L) "Изменить взнос" else "Добавить взнос",
                                onClick = { showExtra = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(10.dp))
                    BudgetCard(contentPadding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Отложено на платежи", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    Money.format(credit.reserved),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (credit.reserved > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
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
                                enabled = credit.reserved > 0L,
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

                item {
                    SectionTitle("График платежей")
                    val rows = projection.rows
                    val shown = rows.take(visibleSchedule)
                    BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        shown.forEachIndexed { index, row ->
                            CreditScheduleRowView(row)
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
                        "По плану осталось выплатить ${Money.format(projection.totalPayments)}, из них проценты ${Money.format(projection.totalInterest)}. " +
                            "Даты — дни платежей; если платить по графику, кредит закроется ${Dates.format(projection.payoffDate)}.",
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
                            "Платежей ещё не было. После оплаты здесь появится история и возможность отменить последний платёж.",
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
                            PaymentHistoryRow(
                                payment = payment,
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

        if (showEditTerms) {
            CreditFormSheet(
                existing = credit,
                onDismiss = { showEditTerms = false },
                onSave = { name, balance, rateBp, mandatory, extra, nextDate, _ ->
                    vm.io {
                        vm.repo.editCreditTerms(creditId, name, balance, rateBp, mandatory, extra, nextDate)
                    }.map { }
                }
            )
        }

        if (showExtra) {
            AmountInputSheet(
                title = "Досрочный платёж в месяц",
                label = "Сумма сверх обязательного платежа",
                confirmText = "Пересчитать график",
                hint = "Если изменить досрочный взнос, приложение пересчитает дату закрытия и график. Обязательный платёж не меняется.",
                initialAmount = credit.plannedExtra,
                onDismiss = { showExtra = false },
                onConfirm = { extra ->
                    vm.io { vm.repo.setCreditExtra(creditId, extra) }.map { }
                }
            )
        }

        if (showTargetDate) {
            CreditTargetDateSheet(
                credit = credit,
                onDismiss = { showTargetDate = false },
                onSave = { targetDate ->
                    vm.io { vm.repo.setCreditTargetDate(creditId, targetDate) }.map { }
                }
            )
        }

        if (showPay) {
            CreditPaySheet(
                credit = credit,
                initialEarlyOverride = payPreset,
                onDismiss = { showPay = false; payPreset = null },
                onPay = { early, paidDate ->
                    vm.io { vm.repo.payCredit(creditId, early, paidDate) }
                        .map { p ->
                            val message = when {
                                p.closed -> "Кредит закрыт"
                                p.earlyPaid < p.plannedExtraBefore && p.targetShifted ->
                                    "Платёж записан. Сохранить дату не удалось — срок закрытия сдвинулся"
                                p.earlyPaid < p.plannedExtraBefore ->
                                    "Платёж записан: досрочный взнос увеличен до ${Money.format(p.plannedExtraAfter)}/мес, дата сохранена"
                                p.plannedExtraAfter < p.plannedExtraBefore ->
                                    "Платёж записан: кредит закроется раньше"
                                else -> "Платёж записан"
                            }
                            showMessage(message)
                        }
                }
            )
        }

        if (showReserve) {
            AmountInputSheet(
                title = "Отложить на кредит",
                label = "Сумма",
                confirmText = "Отложить",
                hint = "Свободно сейчас: ${Money.format(freeBalance)}. Это не расход: деньги просто резервируются под платежи.",
                onDismiss = { showReserve = false },
                onConfirm = { amount ->
                    vm.io { vm.repo.reserveToCredit(creditId, amount, today) }.map { }
                }
            )
        }

        if (showRelease) {
            AmountInputSheet(
                title = "Вернуть резерв с кредита",
                label = "Сумма",
                confirmText = "Вернуть на свободные",
                hint = "Отложено на кредит: ${Money.format(credit.reserved)}. Возврат не считается доходом.",
                initialAmount = credit.reserved,
                onDismiss = { showRelease = false },
                onConfirm = { amount ->
                    vm.io { vm.repo.releaseFromCredit(creditId, amount, today) }.map { }
                }
            )
        }

        if (showDelete) {
            ConfirmDialog(
                title = "Удалить кредит?",
                text = "Кредит можно удалить, только если по нему ещё не было платежей и на нём не отложены деньги. Если вы зачисляли сумму кредита на свободные деньги, она будет списана обратно.",
                onConfirm = {
                    scope.launch {
                        val res = vm.io { vm.repo.deleteCredit(creditId) }
                        res.onSuccess { onBack() }.onFailure { showMessage(it.message ?: "Не удалось удалить кредит") }
                    }
                },
                onDismiss = { showDelete = false }
            )
        }

        val cancelId = cancelPaymentId
        if (cancelId != null) {
            ConfirmDialog(
                title = "Отменить последний платёж?",
                text = "Платёж будет удалён из расходов, остаток долга, досрочный взнос и график вернутся к состоянию до платежа. Отменять можно только последний платёж и только если после него не менялись условия кредита.",
                confirmText = "Отменить платёж",
                dismissText = "Не отменять",
                onConfirm = {
                    scope.launch {
                        val res = vm.io { vm.repo.cancelLastCreditPayment(creditId, cancelId) }
                        res.onSuccess { showMessage("Платёж отменён, график восстановлен") }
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
private fun CreditScheduleRowView(row: CreditScheduleRow) {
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
            buildString {
                append("проценты ${Money.format(row.interest)} · долг ${Money.format(row.principal)}")
                if (row.earlyPart > 0L) append(" · досрочно ${Money.format(row.earlyPart)}")
            },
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
private fun PaymentHistoryRow(payment: CreditPaymentEntity, isLastPayment: Boolean, onCancel: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Платёж от ${Dates.format(payment.paidDate)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "за период до ${Dates.format(payment.dueDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            MoneyText("−${Money.format(payment.totalPaid)}", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            buildString {
                append("обязательный ${Money.format(payment.mandatoryPaid)}")
                append(" · проценты ${Money.format(payment.interest)}")
                append(" · основной долг ${Money.format(payment.principalPaid)}")
                if (payment.earlyPaid > 0L) append(" · досрочно ${Money.format(payment.earlyPaid)}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (payment.reserveUsed > 0L) {
            Text(
                "из отложенного ${Money.format(payment.reserveUsed)} · из свободных ${Money.format(payment.freePaid)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val skippedEarly = payment.earlyPaid < payment.plannedExtraBefore && payment.plannedExtraBefore > 0L
        if (skippedEarly && payment.targetShifted) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Досрочный был пропущен на последнем платёжном периоде: сохранить дату закрытия было невозможно, срок сдвинулся.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (skippedEarly && payment.plannedExtraAfter > payment.plannedExtraBefore) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Пропуск распределён: досрочный взнос увеличен до ${Money.format(payment.plannedExtraAfter)}/мес, дата закрытия сохранена.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        } else if (payment.plannedExtraAfter < payment.plannedExtraBefore && payment.earlyPaid > payment.plannedExtraBefore && !payment.closed) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Досрочно внесено больше плана — дата закрытия стала раньше.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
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
