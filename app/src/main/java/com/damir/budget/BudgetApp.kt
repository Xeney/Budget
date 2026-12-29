package com.damir.budget

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import com.damir.budget.data.AppDatabase
import com.damir.budget.data.BudgetRepository
import com.damir.budget.data.SettingsRepository
import com.damir.budget.work.DailyCheckWorker
import com.damir.budget.work.scheduleDailyCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BudgetApp : Application(), Configuration.Provider {
    val appScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val repository: BudgetRepository by lazy { BudgetRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        createReminderChannel(this)
        // WorkManager uses on-demand initialization (its default initializer is removed in the manifest).
        runCatching { WorkManager.initialize(this, workManagerConfiguration) }
        runCatching { scheduleDailyCheck(this) }
    }
}

const val REMINDER_CHANNEL_ID = "budget_reminders"

fun createReminderChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channel = NotificationChannel(
        REMINDER_CHANNEL_ID,
        "Напоминания",
        NotificationManager.IMPORTANCE_DEFAULT
    ).apply {
        description = "Вопросы о зарплате, платежах по кредитам, долгам и фондам"
    }
    manager.createNotificationChannel(channel)
}
