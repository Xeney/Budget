@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.dialogs

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.OperationEntity
import com.damir.budget.domain.Dates
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.OperationDetailsContent
import com.damir.budget.ui.components.OperationRow

/**
 * Reusable bottom sheet with operations for a category or a chart bar. Comments are shown on each
 * row, and tapping a row shows full operation details inside the same sheet.
 */
@Composable
fun OperationsDrilldownSheet(
    title: String,
    summary: String?,
    operations: List<OperationEntity>,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit
) {
    var selectedOp by remember(operations) { mutableStateOf<OperationEntity?>(null) }
    val sorted = remember(operations) {
        operations.sortedWith(compareByDescending<OperationEntity> { it.date }.thenByDescending { it.id })
    }
    val grouped = remember(sorted) { sorted.groupBy { it.date }.toList().sortedByDescending { it.first } }

    AppBottomSheet(title = title, onDismiss = onDismiss) {
        val selected = selectedOp
        if (selected != null) {
            TextButton(onClick = { selectedOp = null }) { Text("← К списку операций") }
            Spacer(Modifier.height(2.dp))
            OperationDetailsContent(op = selected, categories = categories)
        } else {
            if (!summary.isNullOrBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            if (grouped.isEmpty()) {
                Text(
                    "Операций нет.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                grouped.forEach { (date, list) ->
                    Text(
                        Dates.formatHeader(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                    )
                    list.forEach { op ->
                        OperationRow(
                            op = op,
                            categories = categories,
                            onClick = { selectedOp = op },
                            modifier = Modifier.padding(horizontal = 0.dp)
                        )
                    }
                }
            }
        }
    }
}
