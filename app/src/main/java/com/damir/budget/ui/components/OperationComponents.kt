package com.damir.budget.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import com.damir.budget.domain.Money
import com.damir.budget.ui.components.opKindTitle

/** Formats the signed amount shown on an operation row (all screens use the same rules). */
fun operationAmountText(op: OperationEntity): String = when (op.kind) {
    OpKind.INCOME, OpKind.PERSON_DEBT_COLLECTION, OpKind.LOAN_RECEIVED ->
        "+" + Money.format(op.amount)
    OpKind.EXPENSE, OpKind.FUND_PAYOUT, OpKind.CREDIT_PAYMENT, OpKind.PERSON_DEBT_PAYMENT,
    OpKind.LOAN_ISSUED, OpKind.SAVINGS_PAYOUT ->
        "−" + Money.format(op.amount)
    OpKind.RESERVE_IN, OpKind.RESERVE_OUT, OpKind.SAVINGS_IN, OpKind.SAVINGS_OUT ->
        Money.format(op.amount)
    OpKind.ADJUSTMENT -> Money.formatWithSign(op.freeDelta)
}

fun operationAmountColor(op: OperationEntity, colors: androidx.compose.material3.ColorScheme): Color = when (op.kind) {
    OpKind.INCOME, OpKind.PERSON_DEBT_COLLECTION, OpKind.LOAN_RECEIVED -> colors.primary
    OpKind.RESERVE_IN, OpKind.RESERVE_OUT, OpKind.SAVINGS_IN, OpKind.SAVINGS_OUT,
    OpKind.ADJUSTMENT -> colors.onSurfaceVariant
    else -> colors.onSurface
}

@Composable
fun OperationRow(
    op: OperationEntity,
    categories: List<CategoryEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val incomeLike = op.kind == OpKind.INCOME || op.kind == OpKind.PERSON_DEBT_COLLECTION
    val neutral = op.kind == OpKind.RESERVE_IN || op.kind == OpKind.RESERVE_OUT ||
        op.kind == OpKind.SAVINGS_IN || op.kind == OpKind.SAVINGS_OUT || op.kind == OpKind.ADJUSTMENT

    val icon = when {
        incomeLike -> Icons.Rounded.Add
        neutral -> Icons.Rounded.AccountBalanceWallet
        else -> Icons.Rounded.Remove
    }
    val iconContainer = if (incomeLike) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val iconTint = if (incomeLike) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    val amountColor = operationAmountColor(op, MaterialTheme.colorScheme)

    val categoryName = categories.firstOrNull { it.id == op.categoryId }?.name
    val subtitleParts = ArrayList<String>()
    if (categoryName != null && categoryName != op.title) subtitleParts += categoryName
    if (op.note.isNotBlank()) subtitleParts += op.note
    val subtitle = subtitleParts.joinToString(" · ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                op.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        MoneyText(operationAmountText(op), style = MaterialTheme.typography.titleSmall, color = amountColor)
    }
}

@Composable
fun OperationDetailsContent(
    op: OperationEntity,
    categories: List<CategoryEntity>,
    modifier: Modifier = Modifier
) {
    val categoryName = categories.firstOrNull { it.id == op.categoryId }?.name
    val isDebtPayment = op.kind == OpKind.CREDIT_PAYMENT || op.kind == OpKind.PERSON_DEBT_PAYMENT ||
        op.kind == OpKind.PERSON_DEBT_COLLECTION
    val isLoan = op.kind == OpKind.LOAN_RECEIVED || op.kind == OpKind.LOAN_ISSUED
    Column(modifier) {
        Text(
            opKindTitle(op.kind),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(6.dp))
        MoneyText(
            Money.format(op.amount),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        KeyValueRow("Дата", com.damir.budget.domain.Dates.format(op.date))
        if (categoryName != null) KeyValueRow("Категория", categoryName)
        if (op.note.isNotBlank()) KeyValueRow("Комментарий", op.note)
        if (isDebtPayment) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Это платёж по долгу. Чтобы отменить его, откройте карточку долга — отменить можно только последний платёж.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isLoan) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Операция связана с созданием долга. Удалить её можно только вместе с долгом, пока по нему не было платежей.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
