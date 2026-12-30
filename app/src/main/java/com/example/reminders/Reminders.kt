package com.example.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.FolioDatabase
import com.example.data.local.TaskEntity
import com.example.data.repository.ThemePreferencesRepository
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.stringsForLanguage
import com.example.widget.TodaysTasksWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

object ReminderScheduler {
    private const val PREFS_NAME = "folio_task_reminders"
    private const val KEY_SCHEDULED_IDS = "scheduled_task_ids"
    private const val KEY_TRIGGER_PREFIX = "trigger_ms_"
    private const val DEFAULT_HOUR = 9
    private const val DEFAULT_MINUTE = 0
    private const val DEFAULT_TIME_MINUTES = DEFAULT_HOUR * 60 + DEFAULT_MINUTE
    private const val MAX_ALARMS = 400
    private const val MILLIS_PER_DAY = 86_400_000L

    const val ACTION_TASK_REMINDER = "com.example.reminders.ACTION_TASK_REMINDER"
    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_TITLE = "extra_task_title"

    @Synchronized
    fun sync(context: Context, tasks: List<TaskEntity>) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().toSet()
        val tasksById = tasks.associateBy { it.id }
        val nowMillis = System.currentTimeMillis()

        val upcoming = tasks
            .asSequence()
            .filter { !it.isCompleted && it.dueDateEpochDay != null }
            .mapNotNull { task ->
                val epochDay = task.dueDateEpochDay ?: return@mapNotNull null
                val triggerAtMillis = computeTriggerAtMillis(epochDay, task.dueTimeMinutes)
                if (triggerAtMillis <= nowMillis) {
                    null
                } else {
                    ScheduledCandidate(task = task, triggerAtMillis = triggerAtMillis)
                }
            }
            .sortedBy { it.triggerAtMillis }
            .take(MAX_ALARMS)
            .toList()

        val upcomingIds = upcoming.mapTo(HashSet(upcoming.size)) { it.task.id }
        val editor = prefs.edit()
        val keptDelayedIds = HashSet<String>()

        // Cancel only alarms for tasks that were deleted, completed, had their due date removed,
        // had their scheduled time moved into the past, or were evicted by the 400-alarm limit.
        // Leave unchanged past/delayed alarms intact so an in-flight Doze-delayed alarm is not lost.
        for (taskId in previousIds) {
            val task = tasksById[taskId]
            val shouldCancel = when {
                task == null || task.isCompleted || task.dueDateEpochDay == null -> true
                taskId in upcomingIds -> false
                else -> {
                    val currentTrigger = computeTriggerAtMillis(task.dueDateEpochDay, task.dueTimeMinutes)
                    val previousTrigger = prefs.getLong(triggerKey(taskId), Long.MIN_VALUE)
                    when {
                        currentTrigger > nowMillis -> true
                        previousTrigger != Long.MIN_VALUE && previousTrigger != currentTrigger -> true
                        else -> {
                            keptDelayedIds.add(taskId)
                            false
                        }
                    }
                }
            }

            if (shouldCancel) {
                cancelAlarm(appContext, alarmManager, taskId)
                editor.remove(triggerKey(taskId))
            }
        }

        val scheduledIds = HashSet<String>(upcoming.size + keptDelayedIds.size)
        scheduledIds.addAll(keptDelayedIds)

        // Schedule or replace upcoming alarms (same PendingIntent replaces any prior time)
        for (candidate in upcoming) {
            val pendingIntent = buildAlarmPendingIntent(
                context = appContext,
                taskId = candidate.task.id,
                taskTitle = candidate.task.title,
                flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ) ?: continue
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                candidate.triggerAtMillis,
                pendingIntent
            )
            scheduledIds.add(candidate.task.id)
            editor.putLong(triggerKey(candidate.task.id), candidate.triggerAtMillis)
        }

        editor.putStringSet(KEY_SCHEDULED_IDS, scheduledIds).apply()
    }

    @Synchronized
    internal fun markFired(context: Context, taskId: String) {
        if (taskId.isBlank()) return
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()
        if (taskId !in previousIds) return
        val updatedIds = HashSet(previousIds).apply { remove(taskId) }
        prefs.edit()
            .putStringSet(KEY_SCHEDULED_IDS, updatedIds)
            .remove(triggerKey(taskId))
            .apply()
    }

    internal fun computeTriggerAtMillis(dueDateEpochDay: Long, dueTimeMinutes: Int?): Long {
        val utcCalendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = dueDateEpochDay * MILLIS_PER_DAY
        }
        val clampedMinutes = (dueTimeMinutes ?: DEFAULT_TIME_MINUTES).coerceIn(0, 1439)
        val localCalendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCalendar.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCalendar.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCalendar.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, clampedMinutes / 60)
            set(Calendar.MINUTE, clampedMinutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return localCalendar.timeInMillis
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, taskId: String) {
        val cancelIntent = buildAlarmPendingIntent(
            context = context,
            taskId = taskId,
            taskTitle = "",
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (cancelIntent != null) {
            alarmManager.cancel(cancelIntent)
            cancelIntent.cancel()
        }
    }

    private fun triggerKey(taskId: String): String = "$KEY_TRIGGER_PREFIX$taskId"

    private fun buildAlarmPendingIntent(
        context: Context,
        taskId: String,
        taskTitle: String,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_TASK_REMINDER
            data = Uri.parse("folio://task-reminder/${Uri.encode(taskId)}")
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, taskTitle)
        }
        return PendingIntent.getBroadcast(context, taskId.hashCode(), intent, flags)
    }

    private data class ScheduledCandidate(
        val task: TaskEntity,
        val triggerAtMillis: Long
    )
}

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val taskId = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_ID).orEmpty()
        val rawTitle = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_TITLE)
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ReminderScheduler.markFired(appContext, taskId)

                val prefs = ThemePreferencesRepository(appContext)
                val language = runCatching {
                    prefs.language.first()
                }.getOrDefault(AppLanguage.EN)
                val isAppLockEnabled = ThemePreferencesRepository.isAppLockEnabledSync(appContext) ||
                    runCatching { prefs.appLockEnabled.first() }.getOrDefault(false)
                val copy = reminderCopyFor(language)
                val strings = stringsForLanguage(language)

                ensureNotificationChannel(appContext, copy)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        appContext,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) return@launch
                }

                val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val contentPendingIntent = PendingIntent.getActivity(
                    appContext,
                    taskId.hashCode(),
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val displayTitle = if (isAppLockEnabled) {
                    strings.notificationLockedTitle
                } else {
                    rawTitle?.takeIf { it.isNotBlank() } ?: copy.fallbackTitle
                }
                val displayBody = if (isAppLockEnabled) {
                    strings.notificationLockedBody
                } else {
                    copy.contentText
                }
                val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_reminder)
                    .setContentTitle(displayTitle)
                    .setContentText(displayBody)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(
                        if (isAppLockEnabled) {
                            NotificationCompat.VISIBILITY_PRIVATE
                        } else {
                            NotificationCompat.VISIBILITY_PUBLIC
                        }
                    )
                    .setAutoCancel(true)
                    .setContentIntent(contentPendingIntent)
                    .build()

                val notificationId = if (taskId.isNotEmpty()) {
                    taskId.hashCode()
                } else {
                    System.currentTimeMillis().toInt()
                }
                NotificationManagerCompat.from(appContext).notify(notificationId, notification)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun ensureNotificationChannel(context: Context, copy: ReminderCopy) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                copy.channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = copy.channelDescription
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun reminderCopyFor(language: AppLanguage): ReminderCopy = when (language) {
        AppLanguage.EN -> ReminderCopy(
            channelName = "Task Reminders",
            channelDescription = "Scheduled notifications for upcoming tasks",
            fallbackTitle = "Task reminder",
            contentText = "Task due now"
        )
        AppLanguage.FR -> ReminderCopy(
            channelName = "Rappels de tâches",
            channelDescription = "Notifications programmées pour les tâches à venir",
            fallbackTitle = "Rappel de tâche",
            contentText = "Tâche à effectuer maintenant"
        )
        AppLanguage.AR -> ReminderCopy(
            channelName = "تذكيرات المهام",
            channelDescription = "إشعارات مجدولة للمهام القادمة",
            fallbackTitle = "تذكير بمهمة",
            contentText = "مهمة مستحقة الآن"
        )
    }

    private data class ReminderCopy(
        val channelName: String,
        val channelDescription: String,
        val fallbackTitle: String,
        val contentText: String
    )

    companion object {
        const val CHANNEL_ID = "folio_task_reminders"
    }
}

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val tasks = FolioDatabase.getInstance(appContext).taskDao().getAllTasksOnce()
                ReminderScheduler.sync(appContext, tasks)
                TodaysTasksWidgetProvider.refreshAll(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED
        )
    }
}
