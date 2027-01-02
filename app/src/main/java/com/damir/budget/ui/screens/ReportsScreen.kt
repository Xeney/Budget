@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.OperationEntity
import com.damir.budget.domain.BarGrouping
import com.damir.budget.domain.CategorySlice
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.domain.PeriodReport
import com.damir.budget.domain.ReportBar
import com.damir.budget.domain.ReportEngine
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.components.AppBottomSheet
import com.damir.budget.ui.components.AppDatePickerDialog
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.CategoryDonutChart
import com.damir.budget.ui.components.DateFieldButton
import com.damir.budget.ui.components.Dot
import com.damir.budget.ui.components.MoneyText
import com.damir.budget.ui.components.OperationDetailsContent
import com.damir.budget.ui.components.OperationRow
import com.damir.budget.ui.components.ProgressLine
import com.damir.budget.ui.components.ScreenHeader
import com.damir.budget.ui.components.SectionTitle
import com.damir.budget.ui.components.SegmentedTabs
import com.damir.budget.ui.dialogs.OperationsDrilldownSheet
import com.damir.budget.ui.theme.categoryChartColor
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

private data class ReportDrilldown(
    val title: String,
    val summary: String,
    val operations: List<OperationEntity>
)

@Composable
fun ReportsScreen(vm: BudgetViewModel) {
    val operations by vm.operations.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()

    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    var mode by remember { mutableStateOf(0) } // 0 month, 1 year, 2 custom
    var selectedMonth by remember { mutableStateOf(currentMonth) }
    var selectedYear by remember { mutableStateOf(today.year) }
    var customFrom by remember { mutableStateOf(today.withDayOfMonth(1)) }
    var customTo by remember { mutableStateOf(today) }
    var pickerTarget by remember { mutableStateOf<Int?>(null) }
    var showDonutIncome by remember { mutableStateOf(false) }
    var operationsFilter by remember { mutableStateOf(0) }
    var drilldown by remember { mutableStateOf<ReportDrilldown?>(null) }
    var detailOp by remember { mutableStateOf<OperationEntity?>(null) }

    val from: LocalDate
    val to: LocalDate
    when (mode) {
        0 -> {
            from = selectedMonth.atDay(1)
            to = selectedMonth.atEndOfMonth()
        }
        1 -> {
            from = LocalDate.of(selectedYear, 1, 1)
            to = LocalDate.of(selectedYear, 12, 31)
        }
        else -> {
            from = if (customFrom.isAfter(customTo)) customTo else customFrom
            to = if (customFrom.isAfter(customTo)) customFrom else customTo
        }
    }
    val subtitle = when (mode) {
        0 -> Dates.monthTitle(selectedMonth)
        1 -> "$selectedYear год"
        else -> if (from == to) Dates.format(from) else "${Dates.format(from)} — ${Dates.format(to)}"
    }
    val report = remember(operations, categories, from, to) {
        ReportEngine.buildReport(operations, categories, from, to)
    }
    val periodOperations = remember(operations, from, to) {
        operations.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            .sortedWith(compareByDescending<OperationEntity> { it.date }.thenByDescending { it.id })
    }
    val filteredPeriodOperations = remember(periodOperations, operationsFilter) {
        when (operationsFilter) {
            1 -> periodOperations.filter { it.expenseAmount > 0L }
            2 -> periodOperations.filter { it.incomeAmount > 0L }
            3 -> periodOperations.filter { it.incomeAmount == 0L && it.expenseAmount == 0L }
            else -> periodOperations
        }
    }
    val periodGroups = remember(filteredPeriodOperations) {
        filteredPeriodOperations.groupBy { it.date }.toList().sortedByDescending { it.first }
    }

    fun openCategory(slice: CategorySlice, income: Boolean) {
        val categoryOps = periodOperations.filter { op ->
            val amountMatches = if (income) op.incomeAmount > 0L else op.expenseAmount > 0L
            amountMatches && op.categoryId == slice.categoryId
        }
        drilldown = ReportDrilldown(
            title = "Операции: ${slice.name}",
            summary = "${if (income) "Доходы" else "Расходы"}: ${Money.format(slice.amount)} · $subtitle",
            operations = categoryOps
        )
    }

    fun openBar(bar: ReportBar) {
        if (bar.income <= 0L && bar.expense <= 0L) return
        val barOps = operations.filter { !it.date.isBefore(bar.from) && !it.date.isAfter(bar.to) }
        val title = when (report.barGrouping) {
            BarGrouping.DAY -> "Операции за ${Dates.format(bar.from)}"
            BarGrouping.MONTH -> "Операции за ${Dates.monthTitle(YearMonth.from(bar.from))}"
            BarGrouping.YEAR -> "Операции за ${bar.from.year} год"
        }
        drilldown = ReportDrilldown(
            title = title,
            summary = "Доходы: ${Money.format(bar.income)} · Расходы: ${Money.format(bar.expense)}",
            operations = barOps
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp)
    ) {
        item { ScreenHeader(title = "Итоги", subtitle = subtitle) }
        item {
            SegmentedTabs(
                options = listOf("Месяц", "Год", "Период"),
                selectedIndex = mode,
                onSelect = { mode = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
            when (mode) {
                0 -> PeriodSwitcher(
                    title = Dates.monthTitle(selectedMonth),
                    onPrev = { selectedMonth = selectedMonth.minusMonths(1) },
                    onNext = { selectedMonth = selectedMonth.plusMonths(1) },
                    onReset = if (selectedMonth != currentMonth) ({ selectedMonth = currentMonth }) else null
                )
                1 -> PeriodSwitcher(
                    title = "$selectedYear год",
                    onPrev = { selectedYear -= 1 },
                    onNext = { selectedYear += 1 },
                    onReset = if (selectedYear != today.year) ({ selectedYear = today.year }) else null
                )
                else -> {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        DateFieldButton(
                            label = "Начало периода",
                            date = customFrom,
                            onClick = { pickerTarget = 0 }
                        )
                        Spacer(Modifier.height(8.dp))
                        DateFieldButton(
                            label = "Конец периода",
                            date = customTo,
                            onClick = { pickerTarget = 1 }
                        )
                    }
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Главное")
                ReportSummaryCard(report)
            }
        }

        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Куда ушли деньги")
                if (report.expenseByCategory.isEmpty()) {
                    BudgetCard {
                        Text(
                            "За этот период расходов нет.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    CategoryBreakdownCard(
                        slices = report.expenseByCategory,
                        barColor = MaterialTheme.colorScheme.primary,
                        onCategoryClick = { slice -> openCategory(slice, income = false) }
                    )
                }
            }
        }

        if (report.incomeByCategory.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionTitle("Откуда пришли деньги")
                    CategoryBreakdownCard(
                        slices = report.incomeByCategory,
                        barColor = MaterialTheme.colorScheme.primary,
                        onCategoryClick = { slice -> openCategory(slice, income = true) }
                    )
                }
            }
        }

        item {
            val hasBars = report.bars.any { it.income > 0L || it.expense > 0L }
            if (hasBars) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionTitle(
                        when (report.barGrouping) {
                            BarGrouping.DAY -> "Динамика по дням"
                            BarGrouping.MONTH -> "Динамика по месяцам"
                            BarGrouping.YEAR -> "Динамика по годам"
                        }
                    )
                    BudgetCard {
                        CashflowBars(report.bars, onBarClick = { bar -> openBar(bar) })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Нажмите на столбец, чтобы открыть операции за этот период.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Структура")
                DonutCard(
                    report = report,
                    showIncome = showDonutIncome,
                    onToggle = { showDonutIncome = it },
                    onCategoryClick = { slice, income -> openCategory(slice, income) }
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Операции за период")
                SegmentedTabs(
                    options = listOf("Все", "Расходы", "Доходы", "Переводы"),
                    selectedIndex = operationsFilter,
                    onSelect = { operationsFilter = it }
                )
            }
        }

        if (periodGroups.isEmpty()) {
            item {
                BudgetCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        if (periodOperations.isEmpty()) "За этот период операций нет."
                        else "В этом фильтре операций нет.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            periodGroups.forEach { (date, list) ->
                item(key = "report-date-$date") {
                    Text(
                        Dates.formatHeader(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp)
                    )
                }
                items(count = list.size, key = { index -> "report-op-${list[index].id}" }) { index ->
                    val op = list[index]
                    OperationRow(
                        op = op,
                        categories = categories,
                        onClick = { detailOp = op }
                    )
                }
            }
        }
    }

    drilldown?.let { data ->
        OperationsDrilldownSheet(
            title = data.title,
            summary = data.summary,
            operations = data.operations,
            categories = categories,
            onDismiss = { drilldown = null }
        )
    }

    detailOp?.let { op ->
        AppBottomSheet(title = op.title, onDismiss = { detailOp = null }) {
            OperationDetailsContent(op = op, categories = categories)
        }
    }

    when (pickerTarget) {
        0 -> AppDatePickerDialog(
            initialDate = customFrom,
            onDismiss = { pickerTarget = null },
            onDateSelected = { picked ->
                customFrom = picked
                if (customTo.isBefore(picked)) customTo = picked
            },
            title = "Начало периода"
        )
        1 -> AppDatePickerDialog(
            initialDate = customTo,
            onDismiss = { pickerTarget = null },
            onDateSelected = { picked ->
                customTo = picked
                if (customFrom.isAfter(picked)) customFrom = picked
            },
            title = "Конец периода"
        )
        else -> Unit
    }
}

@Composable
private fun PeriodSwitcher(title: String, onPrev: () -> Unit, onNext: () -> Unit, onReset: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrev) {
            Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Предыдущий период")
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (onReset != null) {
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) { Text("Текущий", style = MaterialTheme.typography.labelSmall) }
            }
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Следующий период")
        }
    }
}

@Composable
private fun ReportSummaryCard(report: PeriodReport) {
    val totals = report.totals
    val balanceColor = if (totals.balance >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    BudgetCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Доходы", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(Money.format(totals.income), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f)) {
                Text("Расходы", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(Money.format(totals.expense), style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Доходы − расходы", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(Money.format(totals.balance), style = MaterialTheme.typography.titleLarge, color = balanceColor)
            }
            Column(Modifier.weight(1f)) {
                Text("Чисто отложено", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(
                    if (totals.reserveNet > 0L) "+${Money.format(totals.reserveNet)}" else Money.format(totals.reserveNet),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (totals.reserveNet < 0L) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Пополнено резервов: ${Money.format(totals.reserveIn)} · использовано из резервов: ${Money.format(totals.reserveOut)}. " +
                "Перекладывание в фонды, копилки и резервы не считается расходом — расход возникает при выплате или трате из копилки.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CategoryBreakdownCard(
    slices: List<CategorySlice>,
    barColor: Color,
    onCategoryClick: (CategorySlice) -> Unit
) {
    BudgetCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        slices.forEachIndexed { index, slice ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { onCategoryClick(slice) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        slice.name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${(slice.share * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    MoneyText(Money.format(slice.amount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.height(5.dp))
                ProgressLine(progress = slice.share, color = barColor)
            }
            if (index != slices.lastIndex) Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DonutCard(
    report: PeriodReport,
    showIncome: Boolean,
    onToggle: (Boolean) -> Unit,
    onCategoryClick: (CategorySlice, Boolean) -> Unit
) {
    val slices = if (showIncome) report.incomeByCategory else report.expenseByCategory
    val total = if (showIncome) report.totals.income else report.totals.expense
    BudgetCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SegmentedTabs(
            options = listOf("Расходы", "Доходы"),
            selectedIndex = if (showIncome) 1 else 0,
            onSelect = { onToggle(it == 1) }
        )
        Spacer(Modifier.height(12.dp))
        if (slices.isEmpty()) {
            Text(
                if (showIncome) "За этот период доходов нет." else "За этот период расходов нет.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CategoryDonutChart(
                    slices = slices,
                    centerTitle = if (showIncome) "Доходы" else "Расходы",
                    centerAmount = total,
                    onSliceClick = { slice -> onCategoryClick(slice, showIncome) }
                )
            }
            Spacer(Modifier.height(10.dp))
            slices.forEach { slice ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCategoryClick(slice, showIncome) }
                        .padding(vertical = 6.dp)
                        .testTag("donut_legend_${if (showIncome) "income_" else ""}${slice.name}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Dot(categoryChartColor(slice.categoryId), size = 10.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        slice.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${(slice.share * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    MoneyText(Money.format(slice.amount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Нажмите на сектор или категорию, чтобы открыть операции.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CashflowBars(bars: List<ReportBar>, onBarClick: (ReportBar) -> Unit) {
    val maxValue = bars.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0L
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val chartHeight = 112.dp
    val barWidth = when {
        bars.size > 24 -> 2.dp
        bars.size > 12 -> 3.dp
        else -> 6.dp
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(primary, size = 8.dp)
            Spacer(Modifier.width(5.dp))
            Text("Доходы", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Dot(tertiary, size = 8.dp)
            Spacer(Modifier.width(5.dp))
            Text("Расходы", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEachIndexed { index, bar ->
                val incomeHeight = if (bar.income <= 0L) 0.dp else (chartHeight * (bar.income.toFloat() / maxValue.toFloat())).coerceAtLeast(2.dp)
                val expenseHeight = if (bar.expense <= 0L) 0.dp else (chartHeight * (bar.expense.toFloat() / maxValue.toFloat())).coerceAtLeast(2.dp)
                val clickable = bar.income > 0L || bar.expense > 0L
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = clickable) { onBarClick(bar) }
                        .testTag("report_bar_$index"),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.height(chartHeight),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterHorizontally)
                    ) {
                        Box(
                            Modifier
                                .width(barWidth)
                                .height(incomeHeight)
                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                .background(primary)
                        )
                        Box(
                            Modifier
                                .width(barWidth)
                                .height(expenseHeight)
                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                .background(tertiary)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val showLabel = bars.size <= 12 || index == 0 || index == bars.lastIndex || index % 5 == 0
                    Text(
                        text = if (showLabel) bar.label else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
