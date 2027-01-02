@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.damir.budget.BuildConfig
import com.damir.budget.data.AccentColor
import com.damir.budget.data.AppSettings
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.CategoryType
import com.damir.budget.data.ThemeMode
import com.damir.budget.data.UpdateCheckResult
import com.damir.budget.data.UpdateRelease
import com.damir.budget.data.UpdateRepository
import com.damir.budget.domain.Dates
import com.damir.budget.domain.Money
import com.damir.budget.domain.SalaryEngine
import com.damir.budget.domain.pendingSalaryForMonth
import com.damir.budget.domain.toDomain
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.dialogs.HistoryExportSheet
import com.damir.budget.ui.dialogs.UpdateDialog
import com.damir.budget.ui.theme.accentPreviewColor
import com.damir.budget.ui.components.AppTextField
import com.damir.budget.ui.components.Badge
import com.damir.budget.ui.components.BudgetCard
import com.damir.budget.ui.components.ConfirmDialog
import com.damir.budget.ui.components.ErrorText
import com.damir.budget.ui.components.PrimaryButton
import com.damir.budget.ui.components.SecondaryButton
import com.damir.budget.ui.components.SectionTitle
import com.damir.budget.ui.components.SegmentedTabs
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private data class CategoryEditTarget(val existing: CategoryEntity?, val type: CategoryType)

@Composable
fun SettingsScreen(vm: BudgetViewModel, onBack: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val operations by vm.operations.collectAsStateWithLifecycle()
    val funds by vm.funds.collectAsStateWithLifecycle()
    val savingsJars by vm.savingsJars.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val personDebts by vm.personDebts.collectAsStateWithLifecycle()
    val salarySchedule by vm.salarySchedule.collectAsStateWithLifecycle()
    val salarySkips by vm.salarySkips.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val today = LocalDate.now()
    val currentMonthKey = YearMonth.from(today).let { "%04d-%02d".format(it.year, it.monthValue) }

    var notifAllowed by remember { mutableStateOf(notificationsAllowed(context)) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var categoryDialog by remember { mutableStateOf<CategoryEditTarget?>(null) }
    var showHistoryExport by remember { mutableStateOf(false) }
    var pendingHistoryRange by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    val updateRepository = remember { UpdateRepository() }
    val currentVersion = remember { BuildConfig.VERSION_NAME.removeSuffix("-debug") }
    var checkingUpdates by remember { mutableStateOf(false) }
    var updateRelease by remember { mutableStateOf<UpdateRelease?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifAllowed = notificationsAllowed(context)
        if (!granted) {
            scope.launch { snackbar.showSnackbar("Уведомления запрещены. Их можно включить в настройках телефона.") }
        }
    }
    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = vm.exportBackupTo(uri)
                snackbar.showSnackbar(
                    if (res.isSuccess) "Резервная копия сохранена" else res.exceptionOrNull()?.message ?: "Не удалось сохранить копию"
                )
            }
        }
    }
    val openBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri = uri
    }
    val createCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = vm.exportCsvTo(uri)
                snackbar.showSnackbar(
                    if (res.isSuccess) "Операции выгружены в CSV" else res.exceptionOrNull()?.message ?: "Не удалось сохранить CSV"
                )
            }
        }
    }
    val createHistoryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val range = pendingHistoryRange
        if (uri != null && range != null) {
            scope.launch {
                val res = vm.exportHistoryTo(uri, range.first, range.second)
                snackbar.showSnackbar(
                    if (res.isSuccess) "История для ИИ сохранена" else res.exceptionOrNull()?.message ?: "Не удалось сохранить историю"
                )
            }
        }
        pendingHistoryRange = null
    }

    LaunchedEffect(Unit) {
        notifAllowed = notificationsAllowed(context)
    }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    fun checkUpdates() {
        if (checkingUpdates) return
        checkingUpdates = true
        scope.launch {
            val result = runCatching { updateRepository.checkForUpdate(currentVersion) }
            checkingUpdates = false
            result.onSuccess { check ->
                when (check) {
                    is UpdateCheckResult.UpdateAvailable -> updateRelease = check.release
                    is UpdateCheckResult.UpToDate ->
                        showMessage("У вас последняя версия — ${check.latestVersion}")
                }
            }.onFailure {
                showMessage(it.message ?: "Не удалось проверить обновления")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp)
        ) {
            item {
                SalarySettingsCard(
                    vm = vm,
                    schedule = salarySchedule,
                    pending = pendingSalaryForMonth(salarySchedule, operations, salarySkips, today),
                    skippedThisMonth = salarySkips.any { it.monthKey == currentMonthKey },
                    today = today,
                    onResetSkip = {
                        scope.launch {
                            val res = vm.io { vm.repo.resetSalarySkip(currentMonthKey) }
                            res.onFailure { showMessage(it.message ?: "Не удалось сбросить пропуск") }
                        }
                    },
                    onMessage = { showMessage(it) }
                )
            }

            item {
                SectionTitle("Напоминания и оформление")
                BudgetCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Напоминания", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Вопрос о зарплате в день выплаты и напоминания о платежах за 3 дня или в срок.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = settings.remindersEnabled,
                            onCheckedChange = { enabled ->
                                vm.setRemindersEnabled(enabled)
                                if (enabled && !notifAllowed) {
                                    requestNotificationAccess(context, permissionLauncher)
                                }
                            }
                        )
                    }
                    if (!notifAllowed) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Уведомления на этом телефоне запрещены. Вопрос о зарплате всё равно появится на главном экране, когда вы откроете приложение.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.height(6.dp))
                        SecondaryButton(
                            text = "Разрешить уведомления",
                            onClick = { requestNotificationAccess(context, permissionLauncher) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Оформление", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    SegmentedTabs(
                        options = ThemeMode.values().map { it.label },
                        selectedIndex = settings.themeMode.ordinal,
                        onSelect = { vm.setThemeMode(ThemeMode.values()[it]) }
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("Цвет акцента", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccentColor.values().forEach { accent ->
                            val selected = settings.accentColor == accent
                            val swatch = accentPreviewColor(accent)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                                    .clickable { vm.setAccentColor(accent) }
                                    .semantics { contentDescription = "Цвет акцента: ${accent.label}" }
                                    .padding(if (selected) 3.dp else 0.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(swatch),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Выбран: ${settings.accentColor.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionTitle("Категории")
                BudgetCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        "Категории расходов",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                    categories.filter { it.type == CategoryType.EXPENSE }.forEach { category ->
                        CategoryRow(category) { categoryDialog = CategoryEditTarget(category, CategoryType.EXPENSE) }
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Категории доходов",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    categories.filter { it.type == CategoryType.INCOME }.forEach { category ->
                        CategoryRow(category) { categoryDialog = CategoryEditTarget(category, CategoryType.INCOME) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton(
                            text = "+ Расход",
                            onClick = { categoryDialog = CategoryEditTarget(null, CategoryType.EXPENSE) },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "+ Доход",
                            onClick = { categoryDialog = CategoryEditTarget(null, CategoryType.INCOME) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Системные категории можно переименовать, но не удалить: они используются для зарплаты, кредитов и долгов.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionTitle("Данные")
                BudgetCard {
                    Text(
                        "Всё хранится только на этом телефоне. Резервная копия позволяет перенести данные на новый телефон или восстановить их.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = "Сохранить резервную копию (JSON)",
                        onClick = { createBackupLauncher.launch("budget-backup-${today}.json") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Восстановить из копии",
                        onClick = { openBackupLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Выгрузить операции в CSV",
                        onClick = { createCsvLauncher.launch("budget-operations-${today}.csv") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "История для ИИ",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Один документ Markdown за выбранный период: все операции с комментариями, фонды, копилки, кредиты, долги и зарплата. Удобно загрузить в ИИ для финансового разбора.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        text = "Выгрузить историю для ИИ (Markdown)",
                        onClick = { showHistoryExport = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                SectionTitle("О приложении")
                BudgetCard {
                    Text("Бюджет · версия $currentVersion", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Приложение для личного бюджета: доходы и расходы, фонды с выплатами, кредиты с досрочным погашением и долги людям. " +
                            "Расчёты по кредитам ориентировочные: банк может начислять проценты по-своему. Для важных решений сверяйтесь с графиком банка.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = if (checkingUpdates) "Проверяем обновления…" else "Проверить обновления",
                        onClick = { checkUpdates() },
                        enabled = !checkingUpdates,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Проверка и загрузка обновлений выполняются только по нажатию кнопки через GitHub Releases. В остальное время приложение не обращается в интернет. При обновлении данные и настройки сохраняются.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    categoryDialog?.let { target ->
        CategoryEditDialog(
            target = target,
            onDismiss = { categoryDialog = null },
            onSave = { name ->
                val existing = target.existing
                vm.io {
                    if (existing == null) vm.repo.addCategory(name, target.type)
                    else vm.repo.updateCategory(existing.id, name)
                }.map { }
            },
            onDelete = target.existing?.takeIf { !it.isSystem }?.let { existing ->
                { vm.io { vm.repo.deleteCategory(existing.id) } }
            }
        )
    }

    updateRelease?.let { release ->
        UpdateDialog(
            release = release,
            currentVersion = currentVersion,
            onDismiss = { updateRelease = null }
        )
    }

    if (showHistoryExport) {
        HistoryExportSheet(
            operations = operations,
            fundsCount = funds.size,
            jarsCount = savingsJars.size,
            creditsCount = credits.size,
            debtsCount = personDebts.size,
            onDismiss = { showHistoryExport = false },
            onExport = { from, to ->
                pendingHistoryRange = from to to
                showHistoryExport = false
                createHistoryLauncher.launch("budget-history-${from}_${to}.md")
            }
        )
    }

    val uriToImport = importUri
    if (uriToImport != null) {
        ConfirmDialog(
            title = "Восстановить данные из копии?",
            text = "Все текущие операции, фонды, кредиты, долги и настройки зарплаты будут заменены данными из файла. Действие нельзя отменить.",
            confirmText = "Восстановить",
            onConfirm = {
                scope.launch {
                    val res = vm.importBackupFrom(uriToImport)
                    snackbar.showSnackbar(
                        if (res.isSuccess) "Данные восстановлены" else res.exceptionOrNull()?.message ?: "Не удалось восстановить данные"
                    )
                }
                importUri = null
            },
            onDismiss = { importUri = null }
        )
    }
}

private fun notificationsAllowed(context: Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
}

private fun requestNotificationAccess(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<String>
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

@Composable
private fun SalarySettingsCard(
    vm: BudgetViewModel,
    schedule: com.damir.budget.data.SalaryScheduleEntity?,
    pending: Boolean,
    skippedThisMonth: Boolean,
    today: LocalDate,
    onResetSkip: () -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val salaryKey = listOf(schedule?.createdAt, schedule?.expectedAmount, schedule?.dayOfMonth, schedule?.enabled)
    var amountText by remember(salaryKey) {
        mutableStateOf(schedule?.expectedAmount?.let { Money.toInput(it) } ?: "")
    }
    var dayText by remember(salaryKey) {
        mutableStateOf((schedule?.dayOfMonth ?: 5).toString())
    }
    var enabled by remember(salaryKey) { mutableStateOf(schedule?.enabled ?: true) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    BudgetCard {
        Text("Зарплата", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Автоматический учёт: в день зарплаты приложение спросит, пришла ли ожидаемая сумма. До вашего подтверждения доход не записывается — можно указать другую сумму или пропустить месяц.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        com.damir.budget.ui.components.AmountInputField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            label = "Ожидаемая зарплата",
            textSize = 20,
            isError = error != null
        )
        Spacer(Modifier.height(6.dp))
        AppTextField(
            value = dayText,
            onValueChange = { value ->
                dayText = value.filter { it.isDigit() }.take(2)
                error = null
            },
            label = "День месяца (1–31)",
            keyboardType = KeyboardType.Number
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Спрашивать каждый месяц", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Если день выпадает на 29–31 число, вопрос появится в последний день месяца.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = enabled, onCheckedChange = { enabled = it; error = null })
        }
        Spacer(Modifier.height(8.dp))
        val scheduleDomain = schedule?.toDomain()
        val statusText = when {
            schedule == null -> "Зарплата пока не настроена."
            !schedule.enabled -> "Автоматические вопросы выключены."
            pending -> "Вопрос уже ждёт ответа на главном экране."
            skippedThisMonth -> "В этом месяце зарплата пропущена."
            else -> "Следующий вопрос: ${Dates.format(SalaryEngine.nextAskDate(scheduleDomain!!, today))}."
        }
        Text(
            statusText,
            style = MaterialTheme.typography.bodySmall,
            color = if (pending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (skippedThisMonth && !pending) {
            TextButton(onClick = onResetSkip) { Text("Спросить снова в этом месяце") }
        }
        ErrorText(error)
        Spacer(Modifier.height(8.dp))
        PrimaryButton(
            text = if (saving) "Сохраняем…" else "Сохранить настройки зарплаты",
            enabled = !saving,
            onClick = {
                val amount = Money.parseKopecks(amountText)
                val day = dayText.toIntOrNull()
                when {
                    amount == null || amount <= 0L -> error = "Введите ожидаемую сумму зарплаты"
                    day == null || day !in 1..31 -> error = "День месяца должен быть от 1 до 31"
                    else -> {
                        saving = true
                        scope.launch {
                            val res = vm.io { vm.repo.saveSalarySchedule(amount, day, enabled) }
                            saving = false
                            res.onSuccess { onMessage("Настройки зарплаты сохранены") }
                                .onFailure { error = it.message ?: "Не удалось сохранить настройки" }
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun CategoryRow(category: CategoryEntity, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            category.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        if (category.isSystem) {
            Badge("системная", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            Icons.Rounded.Edit,
            contentDescription = "Изменить",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(18.dp)
        )
    }
}

@Composable
private fun CategoryEditDialog(
    target: CategoryEditTarget,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> Result<Unit>,
    onDelete: (suspend () -> Result<Unit>)?
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(target.existing?.name ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    target.existing == null && target.type == CategoryType.EXPENSE -> "Новая категория расходов"
                    target.existing == null -> "Новая категория доходов"
                    else -> "Изменить категорию"
                }
            )
        },
        text = {
            Column {
                AppTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = "Название",
                    isError = error != null
                )
                if (target.existing?.isSystem == true) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Системная категория используется в расчётах. Её можно переименовать, но нельзя удалить.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ErrorText(error)
                if (onDelete != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { confirmDelete = true },
                        contentPadding = PaddingValues(horizontal = 0.dp)
                    ) { Text("Удалить категорию", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    val clean = name.trim()
                    if (clean.isEmpty()) {
                        error = "Введите название"
                    } else {
                        saving = true
                        scope.launch {
                            val res = onSave(clean)
                            saving = false
                            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось сохранить" }
                        }
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )

    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "Удалить категорию?",
            text = "Категорию можно удалить, только если она не используется ни в одной операции и не нужна для выплат фондов.",
            onConfirm = {
                scope.launch {
                    val res = onDelete()
                    res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось удалить категорию" }
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
