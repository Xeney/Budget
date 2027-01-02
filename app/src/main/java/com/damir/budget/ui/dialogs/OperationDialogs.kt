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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.CategoryType
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.OpKind
import com.damir.budget.data.PlanAllocation
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.domain.PlanNeed
import com.damir.budget.ui.components.AmountInputField
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.AppTextField
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.DropdownSelector
import com.damir.budget.ui.components.ErrorText
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.SegmentedTabs
import androidx.compose.material3.TextButton as M3TextButton
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun OperationSheet(
    existing: OperationEntity?,
    initialKind: OpKind,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: suspend (opId: Long?, kind: OpKind, amount: Long, categoryId: Long, date: LocalDate, note: String) -> Result<Unit>,
    onDelete: (suspend () -> Result<Unit>)? = null
) {
    val scope = rememberCoroutineScope()
    val fixedIncome = existing?.salaryMonthKey != null
    var confirmDelete by remember { mutableStateOf(false) }
    val initialKindResolved = when {
        existing?.kind == OpKind.INCOME -> OpKind.INCOME
        existing?.kind == OpKind.EXPENSE -> OpKind.EXPENSE
        initialKind == OpKind.INCOME -> OpKind.INCOME
        else -> OpKind.EXPENSE
    }
    var kind by remember { mutableStateOf(initialKindResolved) }
    val initialAmountText = remember { existing?.let { Money.toInput(it.amount) } ?: "" }
    var amountText by remember { mutableStateOf(initialAmountText) }
    val initialCategoryId = existing?.categoryId
    var categoryId by remember { mutableStateOf(initialCategoryId) }
    val initialDate = remember { existing?.date ?: LocalDate.now() }
    var date by remember { mutableStateOf(initialDate) }
    val initialNote = existing?.note ?: ""
    var note by remember { mutableStateOf(initialNote) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = kind != initialKindResolved || amountText != initialAmountText ||
        categoryId != initialCategoryId || date != initialDate || note != initialNote

    val typeCategories = remember(categories, kind) {
        val type = if (kind == OpKind.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        categories.filter { it.type == type }.sortedBy { it.id }
    }
    val selectedCategory = typeCategories.firstOrNull { it.id == categoryId } ?: typeCategories.firstOrNull()

    AppBottomSheet(
        title = if (existing == null) {
            if (kind == OpKind.INCOME) "Новый доход" else "Новый расход"
        } else if (fixedIncome) "Зарплата за месяц" else "Изменить операцию",
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        if (!fixedIncome) {
            SegmentedTabs(
                options = listOf("Расход", "Доход"),
                selectedIndex = if (kind == OpKind.INCOME) 1 else 0,
                onSelect = {
                    kind = if (it == 1) OpKind.INCOME else OpKind.EXPENSE
                    error = null
                }
            )
            Spacer(Modifier.height(14.dp))
        } else {
            Text(
                "Это подтверждённая зарплата. Если сумма неверная, измените её — месяц останется подтверждённым.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
        }

        AmountInputField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            label = "Сумма",
            isError = error != null
        )
        Spacer(Modifier.height(10.dp))

        if (selectedCategory != null) {
            DropdownSelector(
                label = "Категория",
                selected = selectedCategory,
                options = typeCategories,
                optionLabel = { it.name },
                onSelect = { categoryId = it.id; error = null }
            )
        } else {
            Text("Нет доступных категорий", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(10.dp))

        DateFieldButton(label = "Дата", date = date, onClick = { showDatePicker = true })
        Spacer(Modifier.height(10.dp))

        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Комментарий (необязательно)",
            singleLine = false
        )

        ErrorText(error, Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))

        PrimaryButton(
            text = if (saving) "Сохраняем…" else "Сохранить",
            enabled = !saving,
            modifier = Modifier.testTag("operation_save"),
            onClick = {
                val amount = Money.parseKopecks(amountText)
                val cat = selectedCategory
                when {
                    amount == null || amount <= 0L -> error = "Введите сумму больше нуля"
                    cat == null -> error = "Выберите категорию"
                    else -> {
                        saving = true
                        scope.launch {
                            val result = onSave(existing?.id, kind, amount, cat.id, date, note)
                            saving = false
                            result.onSuccess { onDismiss() }
                                .onFailure { error = it.message ?: "Не удалось сохранить" }
                        }
                    }
                }
            }
        )

        if (existing != null && onDelete != null) {
            Spacer(Modifier.height(6.dp))
            M3TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Удалить операцию", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date = it }
        )
    }

    if (confirmDelete && existing != null && onDelete != null) {
        ConfirmDialog(
            title = "Удалить операцию?",
            text = if (fixedIncome) {
                "Доход по зарплате будет удалён, и приложение снова спросит о зарплате за этот месяц."
            } else {
                "Операция будет удалена. Свободный баланс и итоги пересчитаются."
            },
            onConfirm = {
                scope.launch {
                    val res = onDelete()
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось удалить операцию" }
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
fun AdjustBalanceDialog(
    currentFree: Long,
    onDismiss: () -> Unit,
    onSave: suspend (target: Long, note: String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    var amountText by remember { mutableStateOf(if (currentFree > 0L) Money.toInput(currentFree) else "") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сколько денег сейчас?") },
        text = {
            Column {
                Text(
                    "Укажите свободные деньги — то, что ещё не отложено в фонды и резервы. Приложение создаст корректировку баланса, она не считается доходом.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                AmountInputField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = "Свободные деньги",
                    textSize = 20
                )
                AppTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "Комментарий (необязательно)"
                )
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    val target = Money.parseKopecks(amountText)
                    if (target == null) {
                        error = "Введите сумму"
                    } else {
                        saving = true
                        scope.launch {
                            val res = onSave(target, note)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message }
                        }
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun PlanAllocationSheet(
    needs: List<PlanNeed>,
    freeBalance: Long,
    onDismiss: () -> Unit,
    onAllocate: suspend (List<PlanAllocation>) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val initialTexts = remember(needs) { needs.map { Money.toInput(it.amount) } }
    val texts = remember(needs) {
        mutableStateListOf<String>().apply { addAll(initialTexts) }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = texts.toList() != initialTexts

    val parsed = texts.map { Money.parseKopecks(it) ?: 0L }
    val total = parsed.sum()
    val invalid = texts.indices.any { texts[it].isNotBlank() && Money.parseKopecks(texts[it]) == null }
    val shortage = (total - freeBalance).coerceAtLeast(0L)

    AppBottomSheet(title = "Разложить по плану", onDismiss = onDismiss, hasUnsavedChanges = dirty) {
        Text(
            "Деньги перейдут из свободных в фонды, копилки и резервы — это не расход. Суммы можно изменить.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Свободно", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Money.format(freeBalance), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))

        needs.forEachIndexed { index, need ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(need.title, style = MaterialTheme.typography.titleSmall)
                Text(need.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                AmountInputField(
                    value = texts[index],
                    onValueChange = { texts[index] = it; error = null },
                    label = "Сумма",
                    textSize = 18
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Итого отложить", style = MaterialTheme.typography.titleMedium)
            Text(Money.format(total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (shortage > 0L) {
            ErrorText("Не хватает ${Money.format(shortage)} свободных денег")
        }
        if (invalid) {
            ErrorText("Проверьте введённые суммы")
        }
        ErrorText(error)
        Spacer(Modifier.height(12.dp))

        PrimaryButton(
            text = if (saving) "Откладываем…" else "Отложить ${Money.format(total)}",
            enabled = !saving && total > 0L && shortage == 0L && !invalid,
            modifier = Modifier.testTag("plan_allocate_confirm"),
            onClick = {
                val allocations = needs.mapIndexedNotNull { index, need ->
                    val amount = parsed[index]
                    if (amount > 0L) PlanAllocation(need.kind, need.refId, amount) else null
                }
                saving = true
                scope.launch {
                    val res = onAllocate(allocations)
                    saving = false
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось разложить деньги" }
                }
            }
        )
    }
}
