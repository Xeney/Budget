@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.damir.budget.data.AppSettings
import com.damir.budget.data.DAILY_EXPENSE_OPTIONS
import com.damir.budget.data.DAILY_INCOME_OPTIONS
import com.damir.budget.data.OpKind
import com.damir.budget.data.dailyKindLabel
import com.damir.budget.ui.components.AppBottomSheet

/**
 * Filter of the daily sums shown in the day headers of the Operations screen.
 * Changes are applied immediately and stored in DataStore; no Settings section is used.
 */
@Composable
fun DailySumsFilterSheet(
    settings: AppSettings,
    onToggleExpense: (OpKind, Boolean) -> Unit,
    onToggleIncome: (OpKind, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AppBottomSheet(title = "Суммы за день", onDismiss = onDismiss) {
        Text(
            "Выберите, какие операции учитывать в суммах справа от даты в «Операциях». " +
                "Настройка влияет только на эти суммы — фильтры списка и «Итоги» не меняются.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Переводы в фонды, резервы и копилки, а также корректировки баланса в суммы не входят.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        Text("Расходы", style = MaterialTheme.typography.titleSmall)
        DAILY_EXPENSE_OPTIONS.forEach { kind ->
            DailyKindRow(
                kind = kind,
                checked = kind in settings.dailyExpenseKinds,
                onCheckedChange = { onToggleExpense(kind, it) }
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Доходы", style = MaterialTheme.typography.titleSmall)
        DAILY_INCOME_OPTIONS.forEach { kind ->
            DailyKindRow(
                kind = kind,
                checked = kind in settings.dailyIncomeKinds,
                onCheckedChange = { onToggleIncome(kind, it) }
            )
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = onReset,
            modifier = Modifier.testTag("daily_filter_reset")
        ) { Text("Сбросить по умолчанию") }
        Text(
            "По умолчанию учитываются операции, которые считаются расходами и доходами в «Итогах». " +
                "Выдача и получение денег в долг по умолчанию выключены.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DailyKindRow(
    kind: OpKind,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 7.dp)
            .testTag("daily_kind_${kind.name}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            dailyKindLabel(kind),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
