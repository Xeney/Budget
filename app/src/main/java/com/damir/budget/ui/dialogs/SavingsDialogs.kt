@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.dialogs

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
import com.damir.budget.data.SavingsGoalDraft
import com.damir.budget.data.SavingsGoalEntity
import com.damir.budget.data.SavingsJarEntity
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.ui.components.AmountInputField
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.AppTextField
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.DropdownSelector
import com.damir.budget.ui.components.ErrorText
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.SecondaryButton
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class GoalRowUi(
    val name: String = "",
    val amountText: String = ""
)

@Composable
fun SavingsJarEditSheet(
    jar: SavingsJarEntity?,
    existingGoals: List<SavingsGoalEntity>,
    onDismiss: () -> Unit,
    onSave: suspend (
        name: String,
        note: String,
        targetAmount: Long,
        monthlyAmount: Long,
        targetDate: LocalDate?,
        goals: List<SavingsGoalDraft>
    ) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val initialName = jar?.name ?: ""
    val initialNote = jar?.note ?: ""
    val initialTarget = jar?.targetAmount?.let { Money.toInput(it) } ?: ""
    val initialMonthly = jar?.monthlyAmount?.takeIf { it > 0L }?.let { Money.toInput(it) } ?: ""
    val initialDate = jar?.targetDate
    val initialRows = remember(existingGoals, jar?.id) {
        existingGoals.sortedWith(compareBy<SavingsGoalEntity> { it.orderIndex }.thenBy { it.id })
            .map { GoalRowUi(it.name, Money.toInput(it.amount)) }
    }

    var name by remember { mutableStateOf(initialName) }
    var note by remember { mutableStateOf(initialNote) }
    var targetText by remember { mutableStateOf(initialTarget) }
    var monthlyText by remember { mutableStateOf(initialMonthly) }
    var targetDate by remember { mutableStateOf(initialDate) }
    val rows = remember { mutableStateListOf<GoalRowUi>().apply { addAll(initialRows) } }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val dirty = name != initialName || note != initialNote || targetText != initialTarget ||
        monthlyText != initialMonthly || targetDate != initialDate || rows.toList() != initialRows

    val targetParsed = remember(targetText) { Money.parseKopecks(targetText) }
    val goalsSum = rows.sumOf { Money.parseKopecks(it.amountText) ?: 0L }
    val goalsValid = rows.all { Money.parseKopecks(it.amountText) != null && Money.parseKopecks(it.amountText)!! > 0L }
    val overTarget = targetParsed != null && targetParsed > 0L && goalsSum > targetParsed

    AppBottomSheet(
        title = if (jar == null) "Новая копилка" else "Изменить копилку",
        onDismiss = onDismiss,
        hasUnsavedChanges = dirty
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = "Название копилки",
            supportingText = "Например: «Отпуск», «Ремонт», «Новый телефон»"
        )
        Spacer(Modifier.height(8.dp))
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Заметка (необязательно)",
            singleLine = false
        )
        Spacer(Modifier.height(8.dp))
        AmountInputField(
            value = targetText,
            onValueChange = { targetText = it; error = null },
            label = "Цель — сколько нужно накопить",
            textSize = 20,
            isError = error != null || overTarget
        )
        Spacer(Modifier.height(8.dp))
        AmountInputField(
            value = monthlyText,
            onValueChange = { monthlyText = it; error = null },
            label = "Откладывать в месяц (необязательно)",
            supportingText = "Если указать взнос, копилка появится в «Разложить по плану» на обзоре",
            textSize = 20
        )
        Spacer(Modifier.height(8.dp))

        if (targetDate != null) {
            DateFieldButton(
                label = "Дата цели (необязательно)",
                date = targetDate!!,
                onClick = { showDatePicker = true }
            )
            TextButton(onClick = { targetDate = null }) { Text("Убрать дату цели") }
        } else {
            SecondaryButton(
                text = "Указать дату цели (необязательно)",
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(14.dp))
        Text("Цели внутри копилки", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Деньги распределяются автоматически пропорционально суммам целей — вручную выделять ничего не нужно. " +
                "Сумма целей может быть меньше общей цели: остаток будет «Не распределено».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))

        rows.forEachIndexed { index, row ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
            ) {
                androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Цель ${index + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { rows.removeAt(index); error = null }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить цель ${index + 1}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AppTextField(
                        value = row.name,
                        onValueChange = { rows[index] = row.copy(name = it); error = null },
                        label = "Название цели",
                        supportingText = "Например: «Билеты», «Квартира»"
                    )
                    Spacer(Modifier.height(6.dp))
                    AmountInputField(
                        value = row.amountText,
                        onValueChange = { rows[index] = row.copy(amountText = it); error = null },
                        label = "Сумма цели",
                        textSize = 19
                    )
                }
            }
        }

        if (targetParsed != null && targetParsed > 0L) {
            Spacer(Modifier.height(4.dp))
            val message = when {
                rows.isEmpty() -> "Цели не заданы — вся копилка идёт к общей цели."
                overTarget -> "Суммы целей (${Money.format(goalsSum)}) больше общей цели (${Money.format(targetParsed)})"
                else -> "Распределено по целям: ${Money.format(goalsSum)} из ${Money.format(targetParsed)} · " +
                    "не распределено: ${Money.format((targetParsed - goalsSum).coerceAtLeast(0L))}"
            }
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (overTarget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedButton(
            onClick = {
                rows.add(GoalRowUi())
                error = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .testTag("jar_add_goal")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Добавить цель")
        }

        ErrorText(error, Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else "Сохранить копилку",
            enabled = !saving,
            modifier = Modifier.testTag("jar_form_save"),
            onClick = {
                val cleanName = name.trim()
                val target = targetParsed
                val monthly = if (monthlyText.isBlank()) 0L else Money.parseKopecks(monthlyText)
                when {
                    cleanName.isEmpty() -> error = "Введите название копилки"
                    target == null || target <= 0L -> error = "Введите цель больше нуля"
                    monthly == null -> error = "Проверьте ежемесячный взнос"
                    overTarget -> error = "Суммы целей больше общей цели"
                    !goalsValid -> error = "Проверьте названия и суммы целей"
                    else -> {
                        val drafts = ArrayList<SavingsGoalDraft>()
                        rows.forEachIndexed { index, row ->
                            val cleanGoal = row.name.trim()
                            val amount = Money.parseKopecks(row.amountText) ?: 0L
                            if (cleanGoal.isEmpty()) {
                                error = "Введите название цели ${index + 1}"
                                return@PrimaryButton
                            }
                            if (amount <= 0L) {
                                error = "Проверьте сумму цели ${index + 1}"
                                return@PrimaryButton
                            }
                            drafts += SavingsGoalDraft(cleanGoal, amount)
                        }
                        saving = true
                        scope.launch {
                            val res = onSave(cleanName, note, target, monthly, targetDate, drafts)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось сохранить копилку" }
                        }
                    }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = targetDate ?: LocalDate.now().plusMonths(1),
            onDismiss = { showDatePicker = false },
            onDateSelected = { targetDate = it },
            title = "Дата цели"
        )
    }
}

@Composable
fun SavingsDepositSheet(
    jar: SavingsJarEntity,
    freeBalance: Long,
    initialAmount: Long? = null,
    title: String = "Отложить в копилку",
    onDismiss: () -> Unit,
    onConfirm: suspend (amount: Long, date: LocalDate, note: String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val initialAmountText = remember { initialAmount?.let { Money.toInput(it) } ?: "" }
    val initialDate = remember { LocalDate.now() }
    var amountText by remember { mutableStateOf(initialAmountText) }
    var date by remember { mutableStateOf(initialDate) }
    var note by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = amountText != initialAmountText || date != initialDate || note.isNotBlank()

    AppBottomSheet(title = title, onDismiss = onDismiss, hasUnsavedChanges = dirty) {
        Text(
            "Свободно: ${Money.format(freeBalance)} · в копилке: ${Money.format(jar.balance)} из ${Money.format(jar.targetAmount)}. " +
                "Деньги перейдут из свободных в копилку — это не расход. Цели пересчитаются автоматически.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        AmountInputField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            label = "Сумма",
            isError = error != null
        )
        TextButton(onClick = { amountText = Money.toInput(freeBalance); error = null }) {
            Text("Вся свободная сумма (${Money.format(freeBalance)})")
        }
        DateFieldButton(label = "Дата", date = date, onClick = { showDatePicker = true })
        Spacer(Modifier.height(8.dp))
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Комментарий (необязательно)",
            singleLine = false
        )
        ErrorText(error, Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Откладываем…" else "Отложить",
            enabled = !saving,
            modifier = Modifier.testTag("jar_deposit_confirm"),
            onClick = {
                val amount = Money.parseKopecks(amountText)
                when {
                    amount == null || amount <= 0L -> error = "Введите сумму больше нуля"
                    amount > freeBalance -> error = "Недостаточно свободных денег: доступно ${Money.format(freeBalance)}"
                    else -> {
                        saving = true
                        scope.launch {
                            val res = onConfirm(amount, date, note)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось отложить" }
                        }
                    }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date = it }
        )
    }
}

@Composable
fun SavingsWithdrawSheet(
    jar: SavingsJarEntity,
    onDismiss: () -> Unit,
    onConfirm: suspend (amount: Long, date: LocalDate, note: String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val initialDate = remember { LocalDate.now() }
    var amountText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var note by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = amountText.isNotBlank() || date != initialDate || note.isNotBlank()

    AppBottomSheet(title = "Вернуть из копилки", onDismiss = onDismiss, hasUnsavedChanges = dirty) {
        Text(
            "В копилке: ${Money.format(jar.balance)}. Деньги вернутся на свободные — это не доход и не расход.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        AmountInputField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            label = "Сумма",
            isError = error != null
        )
        TextButton(onClick = { amountText = Money.toInput(jar.balance); error = null }) {
            Text("Вся сумма из копилки (${Money.format(jar.balance)})")
        }
        DateFieldButton(label = "Дата", date = date, onClick = { showDatePicker = true })
        Spacer(Modifier.height(8.dp))
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Комментарий (необязательно)",
            singleLine = false
        )
        ErrorText(error, Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Возвращаем…" else "Вернуть на свободные",
            enabled = !saving,
            modifier = Modifier.testTag("jar_withdraw_confirm"),
            onClick = {
                val amount = Money.parseKopecks(amountText)
                when {
                    amount == null || amount <= 0L -> error = "Введите сумму больше нуля"
                    amount > jar.balance -> error = "В копилке только ${Money.format(jar.balance)}"
                    else -> {
                        saving = true
                        scope.launch {
                            val res = onConfirm(amount, date, note)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось вернуть деньги" }
                        }
                    }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date = it }
        )
    }
}

@Composable
fun SavingsSpendSheet(
    jar: SavingsJarEntity,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onConfirm: suspend (amount: Long, categoryId: Long, date: LocalDate, note: String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val expenseCategories = remember(categories) {
        categories.filter { it.type == CategoryType.EXPENSE }.sortedBy { it.id }
    }
    val defaultCategory = expenseCategories.firstOrNull { it.id == AppDatabase.CATEGORY_OTHER_EXPENSE }
        ?: expenseCategories.firstOrNull()
    val initialDate = remember { LocalDate.now() }
    var amountText by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf(defaultCategory?.id) }
    var date by remember { mutableStateOf(initialDate) }
    var note by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val dirty = amountText.isNotBlank() || categoryId != defaultCategory?.id || date != initialDate || note.isNotBlank()
    val selectedCategory = expenseCategories.firstOrNull { it.id == categoryId } ?: defaultCategory

    AppBottomSheet(title = "Потратить из копилки", onDismiss = onDismiss, hasUnsavedChanges = dirty) {
        Text(
            "В копилке: ${Money.format(jar.balance)}. Сумма спишется из копилки и станет расходом в «Итогах»; " +
                "прогресс целей пересчитается пропорционально.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        AmountInputField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            label = "Сумма траты",
            isError = error != null
        )
        TextButton(onClick = { amountText = Money.toInput(jar.balance); error = null }) {
            Text("Потратить всю копилку (${Money.format(jar.balance)})")
        }
        if (selectedCategory != null) {
            DropdownSelector(
                label = "Категория расхода",
                selected = selectedCategory,
                options = expenseCategories,
                optionLabel = { it.name },
                onSelect = { categoryId = it.id; error = null }
            )
        } else {
            Text("Нет доступных категорий расходов", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(6.dp))
        DateFieldButton(label = "Дата", date = date, onClick = { showDatePicker = true })
        Spacer(Modifier.height(8.dp))
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Комментарий (необязательно)",
            singleLine = false
        )
        ErrorText(error, Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (saving) "Списываем…" else "Потратить",
            enabled = !saving,
            modifier = Modifier.testTag("jar_spend_confirm"),
            onClick = {
                val amount = Money.parseKopecks(amountText)
                val cat = selectedCategory
                when {
                    amount == null || amount <= 0L -> error = "Введите сумму больше нуля"
                    amount > jar.balance -> error = "В копилке только ${Money.format(jar.balance)}"
                    cat == null -> error = "Выберите категорию"
                    else -> {
                        saving = true
                        scope.launch {
                            val res = onConfirm(amount, cat.id, date, note)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось потратить" }
                        }
                    }
                }
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date = it }
        )
    }
}
