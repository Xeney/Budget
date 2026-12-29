package com.damir.budget.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.damir.budget.BudgetApp
import com.damir.budget.MainActivity
import com.damir.budget.R
import com.damir.budget.REMINDER_CHANNEL_ID
import com.damir.budget.createReminderChannel
import com.damir.budget.domain.Money
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "daily_budget_check"
private const val NOTIFICATION_SALARY = 2001
private const val NOTIFICATION_PAYMENTS = 2002

fun scheduleDailyCheck(context: Context) {
    val now = ZonedDateTime.now()
    var next = now.toLocalDate().atTime(LocalTime.of(9, 0)).atZone(ZoneId.systemDefault())
    if (!next.isAfter(now)) next = next.plusDays(1)
    val initialDelay = Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
    val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request
    )
    // Run once shortly after the first launch so a waiting question appears without delay.
    val oneTime = OneTimeWorkRequestBuilder<DailyCheckWorker>()
        .setInitialDelay(2, TimeUnit.SECONDS)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        "daily_budget_check_now",
        ExistingWorkPolicy.KEEP,
        oneTime
    )
}

class DailyCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BudgetApp ?: return Result.success()
        val notifications = NotificationManagerCompat.from(app)
        val settings = app.settingsRepository.settings.first()
        if (!settings.remindersEnabled) {
            notifications.cancel(NOTIFICATION_SALARY)
            notifications.cancel(NOTIFICATION_PAYMENTS)
            return Result.success()
        }
        if (!canNotify(app)) return Result.success()

        createReminderChannel(app)
        val snapshot = app.repository.reminderSnapshot(LocalDate.now())
        val salaryExpected = snapshot.pendingSalaryExpected
        if (salaryExpected != null) {
            val notification = NotificationCompat.Builder(app, REMINDER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Пришла зарплата?")
                .setContentText("Ожидалось ${Money.format(salaryExpected)}. Подтвердите сумму в приложении.")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Ожидалось ${Money.format(salaryExpected)}. Откройте приложение и подтвердите, пришла ли эта сумма.")
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openAppIntent(app))
                .setAutoCancel(true)
                .build()
            notifications.notify(NOTIFICATION_SALARY, notification)
        } else {
            notifications.cancel(NOTIFICATION_SALARY)
        }

        if (snapshot.lines.isNotEmpty()) {
            val notification = NotificationCompat.Builder(app, REMINDER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (snapshot.lines.size == 1) "Платёж" else "Платежи и взносы")
                .setContentText(snapshot.lines.first())
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(snapshot.lines.joinToString("\n"))
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openAppIntent(app))
                .setAutoCancel(true)
                .build()
            notifications.notify(NOTIFICATION_PAYMENTS, notification)
        } else {
            notifications.cancel(NOTIFICATION_PAYMENTS)
        }
        return Result.success()
    }

    private fun canNotify(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
