package com.damir.budget.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.damir.budget.domain.CategorySlice
import com.damir.budget.domain.Money
import com.damir.budget.ui.theme.categoryChartColor
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Donut chart of category slices with a total in the center. Tapping a slice opens its operations
 * via [onSliceClick]; legend rows in the parent screen use the same callback.
 */
@Composable
fun CategoryDonutChart(
    slices: List<CategorySlice>,
    centerTitle: String,
    centerAmount: Long,
    onSliceClick: (CategorySlice) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = slices.map { categoryChartColor(it.categoryId) }
    val currentOnClick by rememberUpdatedState(onSliceClick)
    val strokeDp = 34.dp
    val totalShare = slices.sumOf { it.share.toDouble() }.toFloat()
    val description = "Круговая диаграмма: $centerTitle, ${Money.format(centerAmount)}" +
        if (slices.isNotEmpty()) ", " + slices.joinToString(", ") { "${it.name} ${(it.share * 100f).toInt()}%" } else ""

    Box(
        modifier = modifier.size(196.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .pointerInput(slices, colors) {
                    detectTapGestures { position ->
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val dx = position.x - centerX
                        val dy = position.y - centerY
                        val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                        val outer = minOf(size.width, size.height) / 2f
                        val strokePx = strokeDp.toPx()
                        val inner = outer - strokePx
                        if (distance in inner..outer) {
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                            angle = ((angle % 360f) + 360f) % 360f
                            var passed = 0f
                            for (i in slices.indices) {
                                val share = if (totalShare > 0f) slices[i].share / totalShare else 0f
                                val sweep = share * 360f
                                if (sweep > 0f && angle >= passed && angle < passed + sweep) {
                                    currentOnClick(slices[i])
                                    break
                                }
                                passed += sweep
                            }
                        }
                    }
                }
        ) {
            val strokePx = strokeDp.toPx()
            val diameter = minOf(size.width, size.height) - strokePx
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            var startAngle = -90f
            slices.forEachIndexed { index, slice ->
                val share = if (totalShare > 0f) slice.share / totalShare else 0f
                val sweep = share * 360f
                if (sweep > 0f) {
                    drawArc(
                        color = colors[index],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                }
                startAngle += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                centerTitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MoneyText(
                Money.format(centerAmount),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
