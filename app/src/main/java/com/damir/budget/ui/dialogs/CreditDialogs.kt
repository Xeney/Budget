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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.damir.budget.data.CreditEntity
import com.damir.budget.domain.CreditEngine
import com.damir.budget.domain.CreditPlanState
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.ui.components.AmountInputField
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.AppTextField
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.ErrorText
import com.damir.budget.ui.components.KeyValueRow
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.SecondaryButton
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun CreditFormSheet(
    existing: CreditEntity?,
    onDismiss: () -> Unit,
    onSave: suspend (
        name: String, balance: Long, rateBp: Long, mandatory: Long,
        extra: Long, nextDueDate: LocalDate, addToFree: Boolean
    ) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val isEdit = existing != null
    val existingState = remember(existing) { existing?.toPlanState() }
    val initialName = existing?.name ?: ""
    val initialBalanceText = existing?.let { Money.toInput(it.balance) } ?: ""
    val initialRateText = existing?.let { Money.formatRate(it.annualRateBp).removeSuffix("%") } ?: ""
    val initialMandatoryText = existing?.let { Money.toInput(it.mandatoryPayment) } ?: ""
    val initialExtraText = existing?.let { if (it.plannedExtra == 0L) "" else Money.toInput(it.plannedExtra) } ?: ""
    val initialNextDate = remember { existingState?.nextDueDate ?: LocalDate.now().plusMonths(1) }
    val initialYearsText = if (isEdit) "" else "3"
    val initialMonthsText = if (isEdit) "" else "0"
    var name by remember { mutableStateOf(initialName) }
    var balanceText by remember { mutableStateOf(initialBalanceText) }
    var rateText by remember { mutableStateOf(initialRateText) }
    var mandatoryText by remember { mutableStateOf(initialMandatoryText) }
    var mandatoryTouched by remember { mutableStateOf(isEdit) }
    var extraText by remember { mutableStateOf(initialExtraText) }
    var nextDate by remember { mutableStateOf(initialNextDate) }
    var yearsText by remember { mutableStateOf(initialYearsText) }
    var monthsText by remember { mutableStateOf(initialMonthsText) }
    var addToFree by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = name != initialName || balanceText != initialBalanceText || rateText != initialRateText ||
        mandatoryText != initialMandatoryText || extraText != initialExtraText || nextDate != initialNextDate ||
        yearsText != initialYearsText || monthsText != initialMonthsText || addToFree

    val balance = Money.parseKopecks(balanceText)
    val rateBp: Long? = if (rateText.isBlank()) 0L else Money.bpFromPercentInput(rateText)
    val years = yearsText.toIntOrNull() ?: 0
    val months = monthsText.toIntOrNull() ?: 0
    val termMonths = years * 12 + months
    val autoMandatory = if (!isEdit && balance != null && balance > 0L && rateBp != null && termMonths > 0) {
        Money.annuityPayment(balance, rateBp, termMonths)
    } else null
    LaunchedEffect(autoMandatory, mandatoryTouched) {
        if (!mandatoryTouched && autoMandatory != null && autoMandatory > 0L) {
            mandatoryText = Money.toInput(autoMandatory)
        }
    }
    val mandatory = Money.parseKopecks(mandatoryText)
    val extra: Long? = if (extraText.isBlank()) 0L else Money.parseKopecks(extraText)

    val previewState: CreditPlanState? = remember(balance, rateBp, mandatory, extra, nextDate, existing?.id) {
        if (balance != null && balance > 0L && rateBp != null && mandatory != null && mandatory > 0L && extra != null) {
            runCatching {
                if (existingState != null) {
                    CreditEngine.withTerms(existingState, balance, rateBp, mandatory, extra, nextDate)
                } else {
                    CreditEngine.newState(balance, rateBp, mandatory, extra, nextDate)
                }
            }.getOrNull()
        } else null
    }
    val preview = remember(previewState) { previewState?.let { CreditEngine.simulate(it) } }

    AppBottomSheet(
        title = if (isEdit) "Условия кредита" else "Новый кредит",
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = "Название кредита",
            supportingText = "Например: «Автокредит», «Карта», «Ипотека»"
        )
        Spacer(Modifier.height(6.dp))

        AmountInputField(
            value = balanceText,
            onValueChange = { balanceText = it; error = null },
            label = if (isEdit) "Остаток основного долга" else "Сумма кредита",
            textSize = 20,
            supportingText = if (isEdit) "Ручное изменение остатка не считается погашением" else null
        )
        Spacer(Modifier.height(6.dp))

        AppTextField(
            value = rateText,
            onValueChange = { rateText = it; error = null },
            label = "Ставка, % годовых",
            keyboardType = KeyboardType.Decimal,
            supportingText = "0 или пусто — если кредит без процентов",
            isError = error != null && rateText.isNotBlank() && rateBp == null
        )
        Spacer(Modifier.height(6.dp))

        if (!isEdit) {
            Text("Срок кредита", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppTextField(
                    value = yearsText,
                    onValueChange = { v -> yearsText = v.filter { it.isDigit() }.take(2); error = null },
                    label = "Лет",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                AppTextField(
                    value = monthsText,
                    onValueChange = { v -> monthsText = v.filter { it.isDigit() }.take(2); error = null },
                    label = "Месяцев",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        AmountInputField(
            value = mandatoryText,
            onValueChange = {
                mandatoryText = it
                mandatoryTouched = true
                error = null
            },
            label = "Обязательный платёж в месяц",
            textSize = 20,
            supportingText = "Можно указать сумму из банка"
        )
        if (!isEdit) {
            TextButton(
                onClick = {
                    mandatoryTouched = false
                    if (autoMandatory != null && autoMandatory > 0L) mandatoryText = Money.toInput(autoMandatory)
                },
                enabled = autoMandatory != null && autoMandatory > 0L
            ) { Text("Рассчитать по сумме, ставке и сроку") }
        }
        Spacer(Modifier.height(2.dp))

        AmountInputField(
            value = extraText,
            onValueChange = { extraText = it; error = null },
            label = "Досрочный платёж в месяц (сверх обязательного)",
            textSize = 20,
            supportingText = "Сколько хотите дополнительно гасить каждый месяц. Можно 0."
        )
        Spacer(Modifier.height(6.dp))

        DateFieldButton(
            label = "Ближайшая дата платежа",
            date = nextDate,
            onClick = { showDatePicker = true }
        )
        Spacer(Modifier.height(10.dp))

        if (preview != null && previewState != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    KeyValueRow(
                        "План в месяц",
                        "${Money.format(mandatory!! + extra!!)}"
                    )
                    KeyValueRow(
                        "Закрытие по плану",
                        "${Dates.format(preview.payoffDate)} · ${preview.periods} мес."
                    )
                    KeyValueRow("Проценты за срок", Money.format(preview.totalInterest))
                    if (preview.totalEarly > 0L) {
                        KeyValueRow("Досрочно за срок", Money.format(preview.totalEarly))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (!isEdit) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Зачислить сумму на свободные деньги", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Включите, если деньги по кредиту уже у вас и должны увеличить свободный остаток. Это не доход.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = addToFree, onCheckedChange = { addToFree = it })
            }
        }

        ErrorText(error)
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else if (isEdit) "Сохранить условия" else "Добавить кредит",
            enabled = !saving,
            modifier = Modifier.testTag("credit_form_save"),
            onClick = {
                val cleanName = name.trim()
                val b = Money.parseKopecks(balanceText)
                val r = if (rateText.isBlank()) 0L else Money.bpFromPercentInput(rateText)
                val m = Money.parseKopecks(mandatoryText)
                val e = if (extraText.isBlank()) 0L else Money.parseKopecks(extraText)
                when {
                    cleanName.isEmpty() -> error = "Введите название кредита"
                    b == null || b <= 0L -> error = "Введите сумму или остаток долга"
                    r == null -> error = "Проверьте ставку: число от 0 до 3000, не больше 2 знаков после запятой"
                    !isEdit && termMonths <= 0 -> error = "Укажите срок кредита: годы и/или месяцы"
                    m == null || m <= 0L -> error = "Укажите обязательный платёж"
                    e == null -> error = "Проверьте сумму досрочного платежа"
                    else -> {
                        saving = true
                        scope.launch {
                            val res = onSave(cleanName, b, r, m, e, nextDate, addToFree)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось сохранить кредит" }
                        }
                    }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = nextDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { nextDate = it }
        )
    }
}

@Composable
fun CreditPaySheet(
    credit: CreditEntity,
    onDismiss: () -> Unit,
    initialEarlyOverride: Long? = null,
    onPay: suspend (early: Long, paidDate: LocalDate) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val state = remember(credit.id, credit.balance, credit.plannedExtra, credit.paidPeriods) { credit.toPlanState() }
    val defaults = remember(state) { CreditEngine.paymentDefaults(state) }
    val initialEarlyText = remember(state) {
        Money.toInput((initialEarlyOverride ?: defaults.plannedEarly).coerceIn(0L, defaults.maxEarly))
    }
    val initialPaidDate = remember { LocalDate.now() }
    var earlyText by remember { mutableStateOf(initialEarlyText) }
    var paidDate by remember { mutableStateOf(initialPaidDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = earlyText != initialEarlyText || paidDate != initialPaidDate

    val parsedEarly: Long? = if (earlyText.isBlank()) null else Money.parseKopecks(earlyText)
    val tooHigh = parsedEarly != null && parsedEarly > defaults.maxEarly
    val early = (parsedEarly ?: 0L).coerceIn(0L, defaults.maxEarly)
    val preview = remember(state, early) { CreditEngine.applyPayment(state, early) }
    val reserveUsed = minOf(credit.reserved, preview.totalPaid)
    val fromFree = preview.totalPaid - reserveUsed
    val total = preview.totalPaid

    val noteText: String
    val noteWarning: Boolean
    when {
        preview.closed -> {
            noteText = "После этого платежа кредит будет закрыт полностью."
            noteWarning = false
        }
        early < state.plannedExtra -> {
            if (preview.targetShifted) {
                noteWarning = true
                noteText = "Сохранить дату не получится: следующий платёж уже после плановой даты. " +
                    "Закрытие сдвинется на ${preview.newTargetDate?.let { Dates.format(it) } ?: "позже"}, " +
                    "досрочный взнос — ${Money.format(preview.newPlannedExtra)}/мес."
            } else {
                noteWarning = false
                noteText = "Досрочный взнос увеличится до ${Money.format(preview.newPlannedExtra)}/мес. " +
                    "Дата закрытия сохранится: ${preview.newTargetDate?.let { Dates.format(it) } ?: "—"}."
            }
        }
        preview.newTargetDate != null && preview.newTargetDate.isBefore(preview.oldTargetDate) -> {
            noteWarning = false
            noteText = "Кредит закроется раньше: ${Dates.format(preview.newTargetDate)} вместо ${Dates.format(preview.oldTargetDate)}."
        }
        else -> {
            noteWarning = false
            noteText = "Дата закрытия не изменится: ${preview.newTargetDate?.let { Dates.format(it) } ?: Dates.format(preview.oldTargetDate)}."
        }
    }

    AppBottomSheet(title = "Платёж по кредиту", onDismiss = onDismiss, hasUnsavedChanges = dirty) {
        Text(credit.name, style = MaterialTheme.typography.titleMedium)
        Text(
            "Период: платёж до ${Dates.format(defaults.dueDate)}" +
                if (defaults.dueDate.isBefore(LocalDate.now())) " · просрочен" else "",
            style = MaterialTheme.typography.bodySmall,
            color = if (defaults.dueDate.isBefore(LocalDate.now())) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                KeyValueRow("Обязательный платёж", Money.format(defaults.mandatoryPaid))
                KeyValueRow("Проценты в платеже", Money.format(preview.interest))
                KeyValueRow("Основной долг", Money.format(preview.principalPaid))
            }
        }
        Spacer(Modifier.height(10.dp))

        AmountInputField(
            value = earlyText,
            onValueChange = { earlyText = it; error = null },
            label = "Досрочный платёж",
            textSize = 20,
            isError = tooHigh,
            supportingText = "По плану: ${Money.format(defaults.plannedEarly)} · максимум: ${Money.format(defaults.maxEarly)}"
        )
        if (defaults.plannedEarly > 0L) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(
                    text = "По плану",
                    onClick = { earlyText = Money.toInput(defaults.plannedEarly); error = null },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Без досрочного",
                    onClick = { earlyText = "0"; error = null },
                    modifier = Modifier.weight(1f),
                    contentColor = MaterialTheme.colorScheme.tertiary
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        DateFieldButton(label = "Дата платежа", date = paidDate, onClick = { showDatePicker = true })
        Spacer(Modifier.height(10.dp))

        Surface(
            color = if (noteWarning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (noteWarning) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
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
                KeyValueRow("Итого к оплате", Money.format(total), fontWeightBold = true)
                KeyValueRow("Из отложенного", Money.format(reserveUsed))
                KeyValueRow("Из свободных денег", Money.format(fromFree))
            }
        }

        if (tooHigh) ErrorText("Досрочный платёж больше остатка. Максимум: ${Money.format(defaults.maxEarly)}")
        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = when {
                saving -> "Записываем…"
                preview.closed -> "Закрыть кредит · ${Money.format(total)}"
                else -> "Оплатить ${Money.format(total)}"
            },
            enabled = !saving && parsedEarly != null && !tooHigh && total > 0L,
            modifier = Modifier.testTag("credit_pay_confirm"),
            onClick = {
                if (parsedEarly == null) {
                    error = "Введите сумму досрочного платежа (можно 0)"
                    return@PrimaryButton
                }
                if (tooHigh) return@PrimaryButton
                saving = true
                scope.launch {
                    val res = onPay(early, paidDate)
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
            onDateSelected = { paidDate = it }
        )
    }
}

@Composable
fun CreditTargetDateSheet(
    credit: CreditEntity,
    onDismiss: () -> Unit,
    onSave: suspend (targetDate: LocalDate) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val state = remember(credit.id, credit.balance, credit.plannedExtra, credit.paidPeriods) { credit.toPlanState() }
    val initialPickedDate = remember(state) { state.plannedPayoffDate ?: state.nextDueDate }
    var pickedDate by remember { mutableStateOf(initialPickedDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val validDate = !pickedDate.isBefore(state.nextDueDate)
    val previewState: CreditPlanState? = remember(pickedDate, validDate) {
        if (!validDate) null else runCatching {
            CreditEngine.withTargetPeriods(state, Dates.monthsInclusive(state.nextDueDate, pickedDate))
        }.getOrNull()
    }
    val previewProjection = remember(previewState) { previewState?.let { CreditEngine.simulate(it) } }

    AppBottomSheet(
        title = "Изменить срок закрытия",
        onDismiss = onDismiss,
        hasUnsavedChanges = pickedDate != initialPickedDate
    ) {
        Text(
            "Выберите дату, к которой хотите закрыть кредит. Приложение пересчитает досрочный платёж так, чтобы успеть к этому сроку.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        DateFieldButton(label = "Закрыть кредит к дате", date = pickedDate, onClick = { showDatePicker = true })
        Spacer(Modifier.height(4.dp))
        Text(
            "Ближайший платёж: ${Dates.format(state.nextDueDate)}. Дата закрытия приходится на день платежа.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        if (!validDate) {
            ErrorText("Дата не может быть раньше ближайшего платежа (${Dates.format(state.nextDueDate)})")
        } else if (previewState != null && previewProjection != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    KeyValueRow("Обязательный платёж", Money.format(state.mandatoryPayment))
                    KeyValueRow("Досрочный платёж", Money.format(previewState.plannedExtra) + "/мес")
                    KeyValueRow("Итого в месяц", Money.format(state.mandatoryPayment + previewState.plannedExtra))
                    KeyValueRow("Закрытие", Dates.format(previewProjection.payoffDate))
                    if (previewProjection.periods > 1) {
                        KeyValueRow("Последний платёж", Money.format(previewProjection.rows.last().payment))
                    }
                }
            }
        }

        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else "Сохранить срок",
            enabled = !saving && validDate && previewState != null,
            onClick = {
                if (!validDate) return@PrimaryButton
                saving = true
                scope.launch {
                    val res = onSave(pickedDate)
                    saving = false
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось изменить срок" }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = pickedDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { pickedDate = it; error = null }
        )
    }
}
