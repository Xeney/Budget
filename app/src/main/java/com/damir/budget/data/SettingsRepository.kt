package com.damir.budget.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) {
    SYSTEM("Как в системе"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

enum class AccentColor(val label: String) {
    GREEN("Зелёный"),
    BLUE("Синий"),
    VIOLET("Фиолетовый"),
    ORANGE("Оранжевый"),
    PINK("Розовый")
}

val DAILY_EXPENSE_OPTIONS: List<OpKind> = listOf(
    OpKind.EXPENSE,
    OpKind.FUND_PAYOUT,
    OpKind.SAVINGS_PAYOUT,
    OpKind.CREDIT_PAYMENT,
    OpKind.PERSON_DEBT_PAYMENT,
    OpKind.LOAN_ISSUED
)

val DAILY_INCOME_OPTIONS: List<OpKind> = listOf(
    OpKind.INCOME,
    OpKind.PERSON_DEBT_COLLECTION,
    OpKind.LOAN_RECEIVED
)

val DEFAULT_DAILY_EXPENSE_KINDS: Set<OpKind> = setOf(
    OpKind.EXPENSE,
    OpKind.FUND_PAYOUT,
    OpKind.SAVINGS_PAYOUT,
    OpKind.CREDIT_PAYMENT,
    OpKind.PERSON_DEBT_PAYMENT
)

val DEFAULT_DAILY_INCOME_KINDS: Set<OpKind> = setOf(
    OpKind.INCOME,
    OpKind.PERSON_DEBT_COLLECTION
)

fun dailyKindLabel(kind: OpKind): String = when (kind) {
    OpKind.EXPENSE -> "Обычные расходы"
    OpKind.FUND_PAYOUT -> "Выплаты из фондов"
    OpKind.SAVINGS_PAYOUT -> "Траты из копилки"
    OpKind.CREDIT_PAYMENT -> "Платежи по кредитам"
    OpKind.PERSON_DEBT_PAYMENT -> "Платежи по долгам людям"
    OpKind.LOAN_ISSUED -> "Выдача денег в долг"
    OpKind.INCOME -> "Обычные доходы"
    OpKind.PERSON_DEBT_COLLECTION -> "Возврат долга вам (проценты)"
    OpKind.LOAN_RECEIVED -> "Получение денег в долг"
    else -> kind.name
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val accentColor: AccentColor = AccentColor.GREEN,
    val dailyExpenseKinds: Set<OpKind> = DEFAULT_DAILY_EXPENSE_KINDS,
    val dailyIncomeKinds: Set<OpKind> = DEFAULT_DAILY_INCOME_KINDS
) {
    val dailySumsCustomized: Boolean
        get() = dailyExpenseKinds != DEFAULT_DAILY_EXPENSE_KINDS || dailyIncomeKinds != DEFAULT_DAILY_INCOME_KINDS
}

private val Context.settingsDataStore by preferencesDataStore(name = "budget_settings")

class SettingsRepository(private val context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val reminders = booleanPreferencesKey("reminders_enabled")
        val accent = stringPreferencesKey("accent_color")
        val dailyExpenseKinds = stringSetPreferencesKey("daily_expense_kinds")
        val dailyIncomeKinds = stringSetPreferencesKey("daily_income_kinds")
    }

    private fun parseKinds(stored: Set<String>?, allowed: List<OpKind>, defaults: Set<OpKind>): Set<OpKind> {
        if (stored == null) return defaults
        return stored.mapNotNull { name -> runCatching { OpKind.valueOf(name) }.getOrNull() }
            .filter { it in allowed }
            .toSet()
    }

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val theme = prefs[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        val accent = prefs[Keys.accent]?.let { runCatching { AccentColor.valueOf(it) }.getOrNull() } ?: AccentColor.GREEN
        AppSettings(
            themeMode = theme,
            remindersEnabled = prefs[Keys.reminders] ?: true,
            accentColor = accent,
            dailyExpenseKinds = parseKinds(
                prefs[Keys.dailyExpenseKinds], DAILY_EXPENSE_OPTIONS, DEFAULT_DAILY_EXPENSE_KINDS
            ),
            dailyIncomeKinds = parseKinds(
                prefs[Keys.dailyIncomeKinds], DAILY_INCOME_OPTIONS, DEFAULT_DAILY_INCOME_KINDS
            )
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.theme] = mode.name }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.reminders] = enabled }
    }

    suspend fun setAccentColor(color: AccentColor) {
        dataStore.edit { it[Keys.accent] = color.name }
    }

    suspend fun setDailyExpenseKinds(kinds: Set<OpKind>) {
        dataStore.edit { it[Keys.dailyExpenseKinds] = kinds.map { kind -> kind.name }.toSet() }
    }

    suspend fun setDailyIncomeKinds(kinds: Set<OpKind>) {
        dataStore.edit { it[Keys.dailyIncomeKinds] = kinds.map { kind -> kind.name }.toSet() }
    }

    suspend fun resetDailyKinds() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.dailyExpenseKinds)
            prefs.remove(Keys.dailyIncomeKinds)
        }
    }
}
