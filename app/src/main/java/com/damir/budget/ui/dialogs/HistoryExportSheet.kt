@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.damir.budget.data.OperationEntity
import com.damir.budget.domain.Dates
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.SegmentedTabs
import java.time.LocalDate

/**
 * Period picker for the Markdown history export. "Всё время" is the default and covers every
 * operation ever recorded.
 */
@Composable
fun HistoryExportSheet(
    operations: List<OperationEntity>,
    fundsCount: Int,
    jarsCount: Int,
    creditsCount: Int,
    debtsCount: Int,
    onDismiss: () -> Unit,
    onExport: (from: LocalDate, to: LocalDate) -> Unit
) {
    val today = LocalDate.now()
    val earliest = operations.minOfOrNull { it.date }
    val latest = operations.maxOfOrNull { it.date }
    val allFrom = minOf(earliest ?: today, today)
    val allTo = maxOf(latest ?: today, today)

    var from by remember { mutableStateOf(allFrom) }
    var to by remember { mutableStateOf(allTo) }
    var preset by remember { mutableStateOf(2) } // 0 month, 1 year, 2 all, -1 custom
    var pickerTarget by remember { mutableStateOf<Int?>(null) }

    val operationsInPeriod = operations.count { !it.date.isBefore(from) && !it.date.isAfter(to) }
    val normalizedFrom = minOf(from, to)
    val normalizedTo = maxOf(from, to)

    AppBottomSheet(title = "История для ИИ", onDismiss = onDismiss) {
        Text(
            "Выгрузите всю финансовую историю за период одним документом Markdown (.md). " +
                "Его можно загрузить в ИИ и советоваться по бюджету: внутри будут все операции с комментариями, " +
                "фонды, копилки, кредиты, долги и зарплата.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Файл сохраняется только на устройство или в выбранное вами облако. Приложение никуда его не отправляет.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        SegmentedTabs(
            options = listOf("Месяц", "Год", "Всё время"),
            selectedIndex = preset,
            onSelect = { index ->
                preset = index
                when (index) {
                    0 -> {
                        from = today.withDayOfMonth(1)
                        to = today
                    }
                    1 -> {
                        from = LocalDate.of(today.year, 1, 1)
                        to = today
                    }
                    else -> {
                        from = allFrom
                        to = allTo
                    }
                }
            }
        )
        Spacer(Modifier.height(10.dp))
        DateFieldButton(
            label = "Начало периода",
            date = from,
            onClick = { pickerTarget = 0 }
        )
        Spacer(Modifier.height(8.dp))
        DateFieldButton(
            label = "Конец периода",
            date = to,
            onClick = { pickerTarget = 1 }
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Период: ${Dates.format(normalizedFrom)} — ${Dates.format(normalizedTo)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))
        BudgetCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
            Text("Что попадёт в документ", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "• Операции за период: $operationsInPeriod шт. — с суммами, категориями и комментариями\n" +
                    "• Сводка доходов и расходов, категории и динамика по месяцам\n" +
                    "• Фонды: $fundsCount — балансы, правила выплат и движения за период\n" +
                    "• Копилки: $jarsCount — балансы, цели и операции\n" +
                    "• Кредиты: $creditsCount — остатки, условия и платежи за период\n" +
                    "• Долги людям: $debtsCount — остатки, условия и платежи за период\n" +
                    "• Зарплата: настройки, пропуски и подтверждения",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "Выгрузить историю",
            onClick = { onExport(normalizedFrom, normalizedTo) },
            modifier = Modifier.testTag("history_export_submit")
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Формат: Markdown (.md), кодировка UTF-8.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    when (pickerTarget) {
        0 -> AppDatePickerDialog(
            initialDate = from,
            onDismiss = { pickerTarget = null },
            onDateSelected = { picked ->
                from = picked
                if (to.isBefore(picked)) to = picked
                preset = -1
            },
            title = "Начало периода"
        )
        1 -> AppDatePickerDialog(
            initialDate = to,
            onDismiss = { pickerTarget = null },
            onDateSelected = { picked ->
                to = picked
                if (from.isAfter(picked)) from = picked
                preset = -1
            },
            title = "Конец периода"
        )
        else -> Unit
    }
}
