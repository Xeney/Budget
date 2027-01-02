package com.damir.budget.ui

import android.app.Application
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.damir.budget.BudgetApp
import com.damir.budget.data.AccentColor
import com.damir.budget.data.AppSettings
import com.damir.budget.data.CategoryEntity
import com.damir.budget.data.CreditEntity
import com.damir.budget.data.CreditPaymentEntity
import com.damir.budget.data.FundEntity
import com.damir.budget.data.OpKind
import com.damir.budget.data.OperationEntity
import com.damir.budget.data.PayoutRuleEntity
import com.damir.budget.data.PersonDebtEntity
import com.damir.budget.data.PersonDebtPaymentEntity
import com.damir.budget.data.SalaryScheduleEntity
import com.damir.budget.data.SalarySkipEntity
import com.damir.budget.data.SavingsGoalEntity
import com.damir.budget.data.SavingsJarEntity
import com.damir.budget.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BudgetViewModel(application: Application) : AndroidViewModel(application) {
    private val app: BudgetApp = application as BudgetApp
    val repo = app.repository
    private val settingsRepo = app.settingsRepository

    private fun <T> Flow<T>.asState(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val categories: StateFlow<List<CategoryEntity>> = repo.categories.asState(emptyList())
    val operations: StateFlow<List<OperationEntity>> = repo.operations.asState(emptyList())
    val funds: StateFlow<List<FundEntity>> = repo.funds.asState(emptyList())
    val savingsJars: StateFlow<List<SavingsJarEntity>> = repo.savingsJars.asState(emptyList())
    val savingsGoals: StateFlow<List<SavingsGoalEntity>> = repo.savingsGoals.asState(emptyList())
    val payoutRules: StateFlow<List<PayoutRuleEntity>> = repo.payoutRules.asState(emptyList())
    val credits: StateFlow<List<CreditEntity>> = repo.credits.asState(emptyList())
    val creditPayments: StateFlow<List<CreditPaymentEntity>> = repo.creditPayments.asState(emptyList())
    val personDebts: StateFlow<List<PersonDebtEntity>> = repo.personDebts.asState(emptyList())
    val personDebtPayments: StateFlow<List<PersonDebtPaymentEntity>> = repo.personDebtPayments.asState(emptyList())
    val salarySchedule: StateFlow<SalaryScheduleEntity?> = repo.salarySchedule.asState(null)
    val salarySkips: StateFlow<List<SalarySkipEntity>> = repo.salarySkips.asState(emptyList())
    val settings: StateFlow<AppSettings> = settingsRepo.settings.asState(AppSettings())

    val freeBalance: StateFlow<Long> = operations
        .map { ops -> ops.sumOf { it.freeDelta } }
        .asState(0L)

    val totalReserved: StateFlow<Long> = combine(funds, savingsJars, credits, personDebts) { f, j, c, d ->
        f.sumOf { it.balance } + j.sumOf { it.balance } + c.sumOf { it.reserved } + d.sumOf { it.reserved }
    }.asState(0L)

    val totalMoney: StateFlow<Long> = combine(freeBalance, totalReserved) { free, reserved ->
        free + reserved
    }.asState(0L)

    private val _plansTab = MutableStateFlow(0)
    val plansTab: StateFlow<Int> = _plansTab.asStateFlow()

    fun setPlansTab(tab: Int) {
        _plansTab.value = tab.coerceIn(0, 3)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) { settingsRepo.setThemeMode(mode) }
    }

    fun setAccentColor(color: AccentColor) {
        viewModelScope.launch(Dispatchers.IO) { settingsRepo.setAccentColor(color) }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setRemindersEnabled(enabled)
            if (!enabled) {
                NotificationManagerCompat.from(getApplication()).cancelAll()
            }
        }
    }

    fun setDailyExpenseKinds(kinds: Set<OpKind>) {
        viewModelScope.launch(Dispatchers.IO) { settingsRepo.setDailyExpenseKinds(kinds) }
    }

    fun setDailyIncomeKinds(kinds: Set<OpKind>) {
        viewModelScope.launch(Dispatchers.IO) { settingsRepo.setDailyIncomeKinds(kinds) }
    }

    fun resetDailyKinds() {
        viewModelScope.launch(Dispatchers.IO) { settingsRepo.resetDailyKinds() }
    }

    suspend fun <T> io(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) { runCatching { block() } }

    suspend fun exportBackupTo(uri: Uri): Result<Unit> = io {
        val json = repo.exportBackupJson()
        val resolver = getApplication<Application>().contentResolver
        val stream = resolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл для записи")
        stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
    }

    suspend fun importBackupFrom(uri: Uri): Result<Unit> = io {
        val resolver = getApplication<Application>().contentResolver
        val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Не удалось открыть файл")
        repo.importBackupJson(text)
    }

    suspend fun exportCsvTo(uri: Uri): Result<Unit> = io {
        val csv = repo.exportOperationsCsv()
        val resolver = getApplication<Application>().contentResolver
        val stream = resolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл для записи")
        stream.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
    }

    suspend fun exportHistoryTo(uri: Uri, from: java.time.LocalDate, to: java.time.LocalDate): Result<Unit> = io {
        val markdown = repo.exportHistoryMarkdown(from, to)
        val resolver = getApplication<Application>().contentResolver
        val stream = resolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл для записи")
        stream.use { it.write(markdown.toByteArray(Charsets.UTF_8)) }
    }
}
