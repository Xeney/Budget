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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.damir.budget.data.AppDatabase
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.CategoryType
import com.damir.budget.data.FundEntity
import com.damir.budget.data.PayoutDraft
import com.damir.budget.data.PayoutRuleEntity
import com.damir.budget.domain.Dates
import com.damir.budget.domain.FundEngine
import com.damir.budget.domain.Money
import com.damir.budget.domain.PayoutOccurrence
import com.damir.budget.domain.Recurrence
import com.damir.budget.domain.toSpec
import com.damir.budget.ui.components.AmountInputField
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.AppTextField
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.DropdownSelector
import com.damir.budget.ui.components.ErrorText
import com.damir.budget.ui.components.PrimaryButton
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class PayoutRowUi(
    val id: Long? = null,
    val title: String = "",
    val amountText: String = "",
    val dueDate: LocalDate = LocalDate.now().plusMonths(1),
    val recurrence: Recurrence = Recurrence.YEARLY,
    val categoryId: Long? = null
)

@Composable
fun AmountInputSheet(
    title: String,
    label: String,
    confirmText: String,
    hint: String? = null,
    initialAmount: Long? = null,
    onDismiss: () -> Unit,
    onConfirm: suspend (Long) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val initialText = remember { initialAmount?.let { Money.toInput(it) } ?: "" }
    var text by remember { mutableStateOf(initialText) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    AppBottomSheet(title = title, onDismiss = onDismiss, hasUnsavedChanges = text != initialText) {
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
        }
        AmountInputField(
            value = text,
            onValueChange = { text = it; error = null },
            label = label,
            isError = error != null
        )
        ErrorText(error)
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else confirmText,
            enabled = !saving,
            modifier = Modifier.testTag("amount_sheet_confirm"),
            onClick = {
                val amount = Money.parseKopecks(text)
                if (amount == null || amount <= 0L) {
                    error = "Введите сумму больше нуля"
                } else {
                    saving = true
                    scope.launch {
                        val res = onConfirm(amount)
                        saving = false
                        res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось выполнить" }
                    }
                }
            }
        )
    }
}

@Composable
fun FundEditSheet(
    fund: FundEntity?,
    existingRules: List<PayoutRuleEntity>,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: suspend (name: String, note: String, payouts: List<PayoutDraft>) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val expenseCategories = remember(categories) {
        categories.filter { it.type == CategoryType.EXPENSE }.sortedBy { it.id }
    }
    val initialName = fund?.name ?: ""
    val initialNote = fund?.note ?: ""
    val initialRows = remember(existingRules) {
        existingRules.sortedBy { it.id }.map {
            PayoutRowUi(
                id = it.id, title = it.title, amountText = Money.toInput(it.amount),
                dueDate = it.firstDueDate, recurrence = it.recurrence, categoryId = it.categoryId
            )
        }
    }
    var name by remember { mutableStateOf(initialName) }
    var note by remember { mutableStateOf(initialNote) }
    fun defaultCategoryFor(fundName: String): Long? {
        val preferred = if (fundName.contains("обуч", ignoreCase = true)) 6L else AppDatabase.CATEGORY_OTHER_EXPENSE
        return expenseCategories.firstOrNull { it.id == preferred }?.id ?: expenseCategories.firstOrNull()?.id
    }
    val rows = remember {
        mutableStateListOf<PayoutRowUi>().apply { addAll(initialRows) }
    }
    var datePickerIndex by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = name != initialName || note != initialNote || rows.toList() != initialRows

    AppBottomSheet(
        title = if (fund == null) "Новый фонд" else "Изменить фонд",
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = "Название фонда",
            supportingText = "Например: «Обучение», «Отпуск», «Подушка безопасности»"
        )
        Spacer(Modifier.height(8.dp))
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Зачем этот фонд (необязательно)",
            singleLine = false
        )
        Spacer(Modifier.height(14.dp))
        Text("Выплаты из фонда", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            if (rows.isEmpty()) {
                "Выплат нет — это копилка: откладывайте сколько хотите. Добавьте выплату, если нужна цель с датой, например 70 000 ₽ каждый январь и август."
            } else {
                "Укажите дату первой выплаты и повтор. Приложение посчитает, сколько откладывать в месяц."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        rows.forEachIndexed { index, row ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Выплата ${index + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { rows.removeAt(index) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить выплату",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AppTextField(
                        value = row.title,
                        onValueChange = { rows[index] = row.copy(title = it); error = null },
                        label = "Название (например, «Январь»)"
                    )
                    Spacer(Modifier.height(6.dp))
                    AmountInputField(
                        value = row.amountText,
                        onValueChange = { rows[index] = row.copy(amountText = it); error = null },
                        label = "Сумма выплаты",
                        textSize = 19
                    )
                    Spacer(Modifier.height(6.dp))
                    DateFieldButton(
                        label = "Дата ближайшей выплаты",
                        date = row.dueDate,
                        onClick = { datePickerIndex = index }
                    )
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "Повтор",
                        selected = row.recurrence,
                        options = Recurrence.values().toList(),
                        optionLabel = { it.label },
                        onSelect = { rows[index] = row.copy(recurrence = it) }
                    )
                    Spacer(Modifier.height(8.dp))
                    val fallbackCategoryId = defaultCategoryFor(name)
                    val selectedCategory = expenseCategories.firstOrNull { it.id == row.categoryId }
                        ?: expenseCategories.firstOrNull { it.id == fallbackCategoryId }
                        ?: expenseCategories.firstOrNull()
                    if (selectedCategory != null) {
                        DropdownSelector(
                            label = "Категория расхода",
                            selected = selectedCategory,
                            options = expenseCategories,
                            optionLabel = { it.name },
                            onSelect = { rows[index] = row.copy(categoryId = it.id) }
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                rows.add(
                    PayoutRowUi(
                        title = "", amountText = "", dueDate = LocalDate.now().plusMonths(1),
                        recurrence = Recurrence.YEARLY, categoryId = defaultCategoryFor(name)
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Добавить выплату")
        }

        ErrorText(error, Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else "Сохранить фонд",
            enabled = !saving,
            modifier = Modifier.testTag("fund_form_save"),
            onClick = {
                val cleanName = name.trim()
                if (cleanName.isEmpty()) {
                    error = "Введите название фонда"
                    return@PrimaryButton
                }
                val drafts = ArrayList<PayoutDraft>()
                rows.forEachIndexed { index, row ->
                    val amount = Money.parseKopecks(row.amountText)
                    if (amount == null || amount <= 0L) {
                        error = "Проверьте сумму выплаты ${index + 1}"
                        return@PrimaryButton
                    }
                    drafts += PayoutDraft(
                        id = row.id,
                        title = row.title.trim().ifEmpty { "Выплата ${index + 1}" },
                        amount = amount,
                        firstDueDate = row.dueDate,
                        recurrence = row.recurrence,
                        categoryId = row.categoryId ?: defaultCategoryFor(name)
                    )
                }
                saving = true
                scope.launch {
                    val res = onSave(cleanName, note, drafts)
                    saving = false
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось сохранить фонд" }
                }
            }
        )
    }

    val pickerIndex = datePickerIndex
    if (pickerIndex != null && pickerIndex in rows.indices) {
        AppDatePickerDialog(
            initialDate = rows[pickerIndex].dueDate,
            onDismiss = { datePickerIndex = null },
            onDateSelected = { picked ->
                if (pickerIndex in rows.indices) rows[pickerIndex] = rows[pickerIndex].copy(dueDate = picked)
            }
        )
    }
}

@Composable
fun FundPayoutSheet(
    occurrences: List<PayoutOccurrence>,
    initialOccurrence: PayoutOccurrence?,
    fundBalance: Long,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onPay: suspend (ruleId: Long, dueDate: LocalDate, amount: Long, paidDate: LocalDate, categoryId: Long, note: String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val expenseCategories = remember(categories) {
        categories.filter { it.type == CategoryType.EXPENSE }.sortedBy { it.id }
    }
    val initial = initialOccurrence ?: occurrences.firstOrNull()
    val initialKey = initial?.let { "${it.rule.id}:${it.dueDate}" } ?: ""
    val initialAmountText = initial?.let { Money.toInput(it.rule.amount) } ?: ""
    val initialPaidDate = remember { LocalDate.now() }
    val initialCategoryId = initial?.rule?.categoryId ?: AppDatabase.CATEGORY_OTHER_EXPENSE
    var selectedKey by remember { mutableStateOf(initialKey) }
    val selected = occurrences.firstOrNull { "${it.rule.id}:${it.dueDate}" == selectedKey } ?: initial ?: occurrences.firstOrNull()
    var amountText by remember { mutableStateOf(initialAmountText) }
    var paidDate by remember { mutableStateOf(initialPaidDate) }
    var categoryId by remember { mutableStateOf(initialCategoryId) }
    var note by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = selectedKey != initialKey || amountText != initialAmountText ||
        paidDate != initialPaidDate || categoryId != initialCategoryId || note.isNotBlank()

    val selectedCategory = expenseCategories.firstOrNull { it.id == categoryId }
        ?: expenseCategories.firstOrNull { it.id == AppDatabase.CATEGORY_OTHER_EXPENSE }
        ?: expenseCategories.firstOrNull()
    val amount = Money.parseKopecks(amountText) ?: 0L
    val fromFund = minOf(fundBalance, amount)
    val fromFree = (amount - fromFund).coerceAtLeast(0L)

    AppBottomSheet(
        title = if (selected?.rule?.recurrence == Recurrence.NONE) "Выплатить из фонда" else "Выплата из фонда",
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        if (selected == null) {
            Text("Нет доступных выплат", color = MaterialTheme.colorScheme.error)
            return@AppBottomSheet
        }
        if (occurrences.size > 1) {
            DropdownSelector(
                label = "Какая выплата",
                selected = selected,
                options = occurrences,
                optionLabel = { "${it.rule.title} · ${Dates.format(it.dueDate)}" },
                onSelect = { occ ->
                    selectedKey = "${occ.rule.id}:${occ.dueDate}"
                    amountText = Money.toInput(occ.rule.amount)
                    categoryId = occ.rule.categoryId ?: categoryId
                    error = null
                }
            )
            Spacer(Modifier.height(8.dp))
        } else {
            Text(
                "${selected.rule.title} · до ${Dates.format(selected.dueDate)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
        }
        AmountInputField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            label = "Сумма выплаты",
            supportingText = if (selected.dueDate.isBefore(LocalDate.now())) "Срок уже прошёл — выплата просрочена" else null
        )
        Spacer(Modifier.height(8.dp))
        DateFieldButton(label = "Дата выплаты", date = paidDate, onClick = { showDatePicker = true })
        Spacer(Modifier.height(10.dp))
        if (selectedCategory != null) {
            DropdownSelector(
                label = "Категория расхода",
                selected = selectedCategory,
                options = expenseCategories,
                optionLabel = { it.name },
                onSelect = { categoryId = it.id }
            )
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Из фонда", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Money.format(fromFund), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Из свободных денег", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Money.format(fromFree), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        AppTextField(value = note, onValueChange = { note = it }, label = "Комментарий (необязательно)")
        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Записываем…" else "Выплатить ${Money.format(amount)}",
            enabled = !saving && amount > 0L && selectedCategory != null,
            modifier = Modifier.testTag("fund_payout_confirm"),
            onClick = {
                if (amount <= 0L) {
                    error = "Введите сумму больше нуля"
                    return@PrimaryButton
                }
                val cat = selectedCategory ?: return@PrimaryButton
                saving = true
                scope.launch {
                    val res = onPay(selected.rule.id, selected.dueDate, amount, paidDate, cat.id, note)
                    saving = false
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось записать выплату" }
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

// Re-exported for screens that compute upcoming payouts.
fun fundUpcomingFor(
    rules: List<PayoutRuleEntity>,
    paidByRule: Map<Long, Set<LocalDate>>
): List<PayoutOccurrence> = FundEngine.upcoming(rules.map { it.toSpec() }, paidByRule)
