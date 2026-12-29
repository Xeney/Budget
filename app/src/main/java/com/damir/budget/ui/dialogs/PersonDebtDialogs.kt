@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.damir.budget.data.PersonDebtEntity
import com.damir.budget.domain.Dates
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.Money
import com.damir.budget.domain.PersonDebtEngine
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.PersonDebtState
import com.damir.budget.ui.components.AmountInputField
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.AppTextField
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.DropdownSelector
import com.damir.budget.ui.components.ErrorText
import com.damir.budget.ui.components.KeyValueRow
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SegmentedTabs
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class DebtDateField { START, NEXT, END }

@Composable
fun PersonDebtFormSheet(
    existing: PersonDebtEntity?,
    initialDirection: DebtDirection = DebtDirection.OWED_BY_ME,
    onDismiss: () -> Unit,
    onSave: suspend (
        personName: String, note: String, principal: Long, rateBp: Long, mode: PersonDebtMode,
        startDate: LocalDate, nextPaymentDate: LocalDate, endDate: LocalDate, moveMoney: Boolean
    ) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val isEdit = existing != null
    val today = remember { LocalDate.now() }
    val startDirection = existing?.direction ?: initialDirection
    val initialName = existing?.personName ?: ""
    val initialNote = existing?.note ?: ""
    val initialPrincipalText = existing?.let { Money.toInput(it.principalBalance) } ?: ""
    val initialRateText = existing?.let { Money.formatRate(it.annualRateBp).removeSuffix("%") } ?: ""
    val initialMode = existing?.mode ?: PersonDebtMode.ANNUITY
    val initialStartDate = existing?.startDate ?: today
    val initialNextDate = existing?.nextPaymentDate ?: today.plusMonths(1)
    val initialEndDate = existing?.endDate ?: today.plusMonths(12)
    var direction by remember { mutableStateOf(startDirection) }
    var personName by remember { mutableStateOf(initialName) }
    var note by remember { mutableStateOf(initialNote) }
    var principalText by remember { mutableStateOf(initialPrincipalText) }
    var rateText by remember { mutableStateOf(initialRateText) }
    var mode by remember { mutableStateOf(initialMode) }
    var startDate by remember { mutableStateOf(initialStartDate) }
    var nextDate by remember { mutableStateOf(initialNextDate) }
    var endDate by remember { mutableStateOf(initialEndDate) }
    var moveMoney by remember { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf<DebtDateField?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = direction != startDirection || personName != initialName || note != initialNote ||
        principalText != initialPrincipalText || rateText != initialRateText || mode != initialMode ||
        startDate != initialStartDate || nextDate != initialNextDate || endDate != initialEndDate || moveMoney

    val principal = Money.parseKopecks(principalText)
    val rateBp: Long? = if (rateText.isBlank()) 0L else Money.bpFromPercentInput(rateText)
    val normalizedNext = if (mode == PersonDebtMode.AT_END) endDate else nextDate
    val state: PersonDebtState? = remember(principal, rateBp, mode, startDate, normalizedNext, endDate) {
        if (principal != null && principal > 0L && rateBp != null) {
            PersonDebtState(
                principal = principal, annualRateBp = rateBp, mode = mode,
                nextPaymentDate = normalizedNext, endDate = endDate, startDate = startDate,
                paymentDay = normalizedNext.dayOfMonth
            )
        } else null
    }
    val validationError: String? = remember(state) {
        state?.let { s -> runCatching { PersonDebtEngine.validate(s) }.exceptionOrNull()?.message }
    }
    val projection = remember(state, validationError) {
        if (state != null && validationError == null) PersonDebtEngine.projection(state, today) else null
    }

    AppBottomSheet(
        title = if (isEdit) "Изменить долг" else "Новый долг человеку",
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        if (isEdit) {
            Text(
                direction.label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
        } else {
            SegmentedTabs(
                options = listOf(DebtDirection.OWED_BY_ME.label, DebtDirection.OWED_TO_ME.label),
                selectedIndex = if (direction == DebtDirection.OWED_BY_ME) 0 else 1,
                onSelect = { direction = if (it == 0) DebtDirection.OWED_BY_ME else DebtDirection.OWED_TO_ME }
            )
            Spacer(Modifier.height(12.dp))
        }

        AppTextField(
            value = personName,
            onValueChange = { personName = it; error = null },
            label = if (direction == DebtDirection.OWED_BY_ME) "Кому я должен" else "Кто мне должен",
            supportingText = if (direction == DebtDirection.OWED_BY_ME) "Имя человека, у которого вы заняли" else "Имя человека, который занял у вас"
        )
        Spacer(Modifier.height(6.dp))

        AmountInputField(
            value = principalText,
            onValueChange = { principalText = it; error = null },
            label = if (isEdit) "Остаток долга" else "Сумма долга",
            textSize = 20,
            supportingText = if (isEdit) "Ручное изменение остатка не считается погашением" else null
        )
        Spacer(Modifier.height(6.dp))

        AppTextField(
            value = rateText,
            onValueChange = { rateText = it; error = null },
            label = "Ставка, % годовых",
            keyboardType = KeyboardType.Decimal,
            supportingText = "0 или пусто — без процентов"
        )
        Spacer(Modifier.height(6.dp))

        DropdownSelector(
            label = "Как платить",
            selected = mode,
            options = PersonDebtMode.values().toList(),
            optionLabel = { it.label },
            onSelect = { mode = it; error = null },
            supportingText = mode.shortDescription
        )
        Spacer(Modifier.height(8.dp))

        if (mode == PersonDebtMode.AT_END) {
            DateFieldButton(
                label = "Дата выдачи долга",
                date = startDate,
                onClick = { datePicker = DebtDateField.START }
            )
            Spacer(Modifier.height(8.dp))
        } else {
            DateFieldButton(
                label = "Ближайший платёж",
                date = nextDate,
                onClick = { datePicker = DebtDateField.NEXT }
            )
            Spacer(Modifier.height(8.dp))
        }

        DateFieldButton(
            label = if (direction == DebtDirection.OWED_BY_ME) "Вернуть до" else "Должны вернуть до",
            date = endDate,
            onClick = { datePicker = DebtDateField.END }
        )

        if (mode == PersonDebtMode.AT_END && direction == DebtDirection.OWED_BY_ME) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Проценты простые: считаются по дням от даты выдачи до даты возврата.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (projection != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    val first = projection.rows.first()
                    val last = projection.rows.last()
                    if (mode == PersonDebtMode.AT_END || projection.rows.size == 1) {
                        KeyValueRow("Платёж", Money.format(first.payment))
                    } else if (mode == PersonDebtMode.ANNUITY) {
                        KeyValueRow("Платёж в месяц", Money.format(first.payment))
                    } else {
                        KeyValueRow("Проценты в месяц", Money.format(first.payment))
                        KeyValueRow("Долг в конце", Money.format(first.balanceAfter))
                    }
                    KeyValueRow("Последний платёж", "${Money.format(last.payment)} · ${Dates.format(last.dueDate)}")
                    KeyValueRow("Проценты за срок", Money.format(projection.totalInterest))
                    if (projection.totalPayments > principal.orZero()) {
                        KeyValueRow("Всего выплат", Money.format(projection.totalPayments))
                    }
                }
            }
        } else if (validationError != null && principal != null && principal > 0L && rateBp != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                validationError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(10.dp))
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Как платить / договорённости (необязательно)",
            singleLine = false,
            supportingText = "Например: наличными 5-го числа или переводом по номеру телефона"
        )

        if (!isEdit) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (direction == DebtDirection.OWED_BY_ME) "Деньги уже получены — добавить в свободные"
                        else "Деньги уже выданы — списать из свободных",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        if (direction == DebtDirection.OWED_BY_ME) "Сумма увеличит свободный остаток. Это не доход."
                        else "Сумма уменьшит свободный остаток. Это не расход.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = moveMoney, onCheckedChange = { moveMoney = it; error = null })
            }
        }

        ErrorText(error)
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else if (isEdit) "Сохранить изменения" else "Добавить долг",
            enabled = !saving,
            modifier = Modifier.testTag("person_debt_form_save"),
            onClick = {
                val cleanName = personName.trim()
                val p = Money.parseKopecks(principalText)
                val r = if (rateText.isBlank()) 0L else Money.bpFromPercentInput(rateText)
                when {
                    cleanName.isEmpty() -> error = "Введите имя человека"
                    p == null || p <= 0L -> error = "Введите сумму долга"
                    r == null -> error = "Проверьте ставку: число от 0 до 3000, не больше 2 знаков после запятой"
                    else -> {
                        val normalizedNextDate = if (mode == PersonDebtMode.AT_END) endDate else nextDate
                        val s = PersonDebtState(
                            principal = p, annualRateBp = r, mode = mode,
                            nextPaymentDate = normalizedNextDate, endDate = endDate,
                            startDate = startDate, paymentDay = normalizedNextDate.dayOfMonth
                        )
                        val invalid = runCatching { PersonDebtEngine.validate(s) }.exceptionOrNull()
                        if (invalid != null) {
                            error = invalid.message
                        } else {
                            saving = true
                            scope.launch {
                                val res = onSave(
                                    cleanName, note, p, r, mode, startDate, normalizedNextDate, endDate,
                                    if (isEdit) false else moveMoney
                                )
                                saving = false
                                res.onSuccess { onDismiss() }.onFailure {
                                    error = it.message ?: "Не удалось сохранить долг"
                                }
                            }
                        }
                    }
                }
            }
        )
    }

    when (datePicker) {
        DebtDateField.START -> AppDatePickerDialog(
            initialDate = startDate,
            onDismiss = { datePicker = null },
            onDateSelected = { startDate = it; error = null }
        )
        DebtDateField.NEXT -> AppDatePickerDialog(
            initialDate = nextDate,
            onDismiss = { datePicker = null },
            onDateSelected = { nextDate = it; error = null }
        )
        DebtDateField.END -> AppDatePickerDialog(
            initialDate = endDate,
            onDismiss = { datePicker = null },
            onDateSelected = { endDate = it; error = null }
        )
        null -> Unit
    }
}

private fun Long?.orZero(): Long = this ?: 0L

@Composable
fun PersonDebtPaySheet(
    debt: PersonDebtEntity,
    onDismiss: () -> Unit,
    onPay: suspend (amount: Long, paidDate: LocalDate) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val state = remember(debt.id, debt.principalBalance, debt.mode, debt.endDate, debt.nextPaymentDate) {
        debt.toState()
    }
    val isPay = debt.direction == DebtDirection.OWED_BY_ME
    val isAtEnd = debt.mode == PersonDebtMode.AT_END
    val today = remember { LocalDate.now() }
    val initialDefaults = remember(state, today) { PersonDebtEngine.paymentDefaults(state, today) }
    val initialAmountText = remember(state, today) {
        Money.toInput(
            if (isAtEnd) PersonDebtEngine.payoffAt(state, today) else initialDefaults.scheduledPayment
        )
    }
    var paidDate by remember { mutableStateOf(today) }
    var amountText by remember { mutableStateOf(initialAmountText) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = amountText != initialAmountText || paidDate != today

    val defaults = remember(state, paidDate) { PersonDebtEngine.paymentDefaults(state, paidDate) }
    val rawAmount: Long? = if (amountText.isBlank()) null else Money.parseKopecks(amountText)
    val tooHigh = !isAtEnd && rawAmount != null && rawAmount > defaults.maxPayment
    val invalidNegative = rawAmount != null && rawAmount <= 0L
    val amount: Long? = rawAmount?.takeIf { it > 0L }?.let { if (isAtEnd) it else minOf(it, defaults.maxPayment) }
    val preview = remember(state, amount, paidDate) {
        if (amount != null) runCatching { PersonDebtEngine.applyPayment(state, amount, paidDate) }.getOrNull() else null
    }
    val afterDefaults = remember(preview) {
        preview?.takeIf { !it.closed }?.newState?.let { PersonDebtEngine.paymentDefaults(it, paidDate) }
    }
    val reserveUsed = if (isPay && preview != null) minOf(debt.reserved, preview.amount) else 0L
    val fromFree = if (isPay && preview != null) preview.amount - reserveUsed else 0L

    AppBottomSheet(
        title = when {
            isAtEnd && isPay -> "Погасить долг"
            isAtEnd -> "Записать возврат"
            isPay -> "Платёж по долгу"
            else -> "Возврат долга"
        },
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        Text(
            if (isPay) "Долг человеку: ${debt.personName}" else "Долг вам: ${debt.personName}",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            when {
                isAtEnd -> "Вернуть до ${Dates.format(debt.endDate)} · полное погашение"
                defaults.dueDate.isBefore(today) -> "Платёж должен был быть ${Dates.format(defaults.dueDate)} · просрочен"
                else -> "Очередной платёж до ${Dates.format(defaults.dueDate)}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (defaults.isOverdue && !isAtEnd) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                if (!isAtEnd) {
                    KeyValueRow("Платёж по графику", Money.format(defaults.scheduledPayment))
                    KeyValueRow("Проценты за период", Money.format(defaults.interestNow))
                    KeyValueRow("Закрыть долг сейчас", Money.format(defaults.maxPayment))
                } else {
                    KeyValueRow("Основной долг", Money.format(state.principal))
                    KeyValueRow(
                        "Проценты по дням",
                        Money.format((preview?.amount ?: 0L) - (preview?.principalPart ?: 0L))
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        AmountInputField(
            value = amountText,
            onValueChange = {
                amountText = it
                error = null
            },
            label = if (isPay) "Сумма платежа" else "Полученная сумма",
            textSize = 20,
            isError = tooHigh || invalidNegative,
            supportingText = if (isAtEnd) null
            else "По плану: ${Money.format(defaults.scheduledPayment)} · максимум: ${Money.format(defaults.maxPayment)}"
        )
        if (!isAtEnd) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(
                    text = "По плану",
                    onClick = {
                        amountText = Money.toInput(defaults.scheduledPayment)
                        error = null
                    },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Закрыть долг",
                    onClick = {
                        amountText = Money.toInput(defaults.maxPayment)
                        error = null
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        DateFieldButton(label = "Дата платежа", date = paidDate, onClick = { showDatePicker = true })
        Spacer(Modifier.height(10.dp))

        if (preview != null && amount != null) {
            val newlyOverdue = !preview.closed && !isAtEnd && preview.newState.nextPaymentDate.isAfter(debt.endDate)
            val noteText: String
            val warning: Boolean
            when {
                preview.closed -> {
                    noteText = "После этого платежа долг будет закрыт полностью."
                    warning = false
                }
                newlyOverdue -> {
                    warning = true
                    noteText = "Срок возврата уже наступил, а остаток ${Money.format(preview.principalAfter)} не закрыт. " +
                        "Долг станет просроченным, проценты продолжат начисляться каждый месяц."
                }
                debt.mode == PersonDebtMode.INTEREST_ONLY -> {
                    warning = false
                    noteText = "Остаток долга: ${Money.format(preview.principalAfter)}. " +
                        "Проценты в следующем месяце: ${Money.format(afterDefaults?.interestNow ?: 0L)}. " +
                        "Срок возврата: ${Dates.format(debt.endDate)}."
                }
                else -> {
                    warning = false
                    noteText = "Следующий платёж по графику: ${Money.format(afterDefaults?.scheduledPayment ?: 0L)}/мес. " +
                        "Срок возврата сохранится: ${Dates.format(debt.endDate)}."
                }
            }
            Surface(
                color = if (warning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (warning) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(noteText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
            Spacer(Modifier.height(10.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    if (isPay) {
                        KeyValueRow("Итого к оплате", Money.format(preview.amount), fontWeightBold = true)
                        KeyValueRow("Из отложенного", Money.format(reserveUsed))
                        KeyValueRow("Из свободных денег", Money.format(fromFree))
                        KeyValueRow("Остаток долга после", Money.format(preview.principalAfter))
                    } else {
                        KeyValueRow("Поступит на свободные", Money.format(preview.amount), fontWeightBold = true)
                        KeyValueRow("Из них проценты (доход)", Money.format(preview.interestPart))
                        KeyValueRow("Возврат основного долга", Money.format(preview.principalPart))
                        KeyValueRow("Остаток долга после", Money.format(preview.principalAfter))
                    }
                }
            }
        }

        if (tooHigh) ErrorText("Максимум сейчас — ${Money.format(defaults.maxPayment)}: этой суммой долг закроется.")
        if (invalidNegative) ErrorText("Сумма должна быть больше нуля.")
        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = when {
                saving -> "Записываем…"
                amount == null -> if (isPay) "Оплатить" else "Получить"
                preview?.closed == true && isPay -> "Закрыть долг · ${Money.format(amount)}"
                preview?.closed == true -> "Получить и закрыть · ${Money.format(amount)}"
                isPay -> "Оплатить ${Money.format(amount)}"
                else -> "Получить ${Money.format(amount)}"
            },
            enabled = !saving && rawAmount != null && rawAmount > 0L && !tooHigh,
            modifier = Modifier.testTag("person_debt_pay_confirm"),
            onClick = {
                val raw = rawAmount
                if (raw == null || raw <= 0L) {
                    error = "Введите сумму больше нуля"
                    return@PrimaryButton
                }
                if (tooHigh) return@PrimaryButton
                saving = true
                scope.launch {
                    val res = onPay(if (isAtEnd) raw else raw, paidDate)
                    saving = false
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось записать платёж" }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = paidDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked ->
                paidDate = picked
                if (isAtEnd) {
                    amountText = Money.toInput(PersonDebtEngine.payoffAt(state, picked))
                }
                error = null
            }
        )
    }
}
