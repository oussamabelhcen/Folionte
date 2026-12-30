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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

object ReminderScheduler {
    private const val PREFS_NAME = "folio_task_reminders"
    private const val KEY_SCHEDULED_IDS = "scheduled_task_ids"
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

        // Cancel all previously scheduled reminders before rescheduling
        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().toSet()
        for (taskId in previousIds) {
            val cancelIntent = buildAlarmPendingIntent(
                context = appContext,
                taskId = taskId,
                taskTitle = "",
                flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (cancelIntent != null) {
                alarmManager.cancel(cancelIntent)
                cancelIntent.cancel()
            }
        }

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

        val scheduledIds = HashSet<String>(upcoming.size)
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
        }

        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, scheduledIds).apply()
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
        val taskTitle = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Task reminder"

        ensureNotificationChannel(appContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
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

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_reminder)
            .setContentTitle(taskTitle)
            .setContentText("Task due now")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val notificationId = if (taskId.isNotEmpty()) taskId.hashCode() else System.currentTimeMillis().toInt()
        NotificationManagerCompat.from(appContext).notify(notificationId, notification)
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Scheduled notifications for upcoming tasks"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "folio_task_reminders"
        private const val CHANNEL_NAME = "Task Reminders"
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
            Intent.ACTION_TIME_CHANGED
        )
    }
}
