package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.MainActivity
import com.example.R
import com.example.data.local.EntityMapper.toDomain
import com.example.data.local.FolioDatabase
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.data.repository.ThemePreferencesRepository
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.stringsForLanguage
import com.example.util.CalendarDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Calendar

class TodaysTasksWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgetInstances(appContext, appWidgetManager, appWidgetIds)
                scheduleMidnightRefresh(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleMidnightRefresh(context.applicationContext)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightRefresh(context.applicationContext)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action in REFRESH_ACTIONS) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, TodaysTasksWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    updateWidgetInstances(appContext, manager, ids)
                    scheduleMidnightRefresh(appContext)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_MIDNIGHT_REFRESH = "com.example.widget.ACTION_WIDGET_MIDNIGHT_REFRESH"
        const val ACTION_OPEN_NEW_TASK = "com.example.widget.ACTION_OPEN_NEW_TASK"
        const val EXTRA_OPEN_NEW_TASK = "extra_widget_open_new_task"

        private const val REQUEST_CODE_MIDNIGHT = 41001
        private const val REQUEST_CODE_OPEN_APP = 41002
        private const val REQUEST_CODE_ADD_TASK = 41003

        private val REFRESH_ACTIONS = setOf(
            ACTION_WIDGET_MIDNIGHT_REFRESH,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, TodaysTasksWidgetProvider::class.java))
            if (ids.isEmpty()) {
                cancelMidnightRefresh(appContext)
                return
            }
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                updateWidgetInstances(appContext, manager, ids)
                scheduleMidnightRefresh(appContext)
            }
        }

        internal suspend fun loadTodayAndOverdueTasks(context: Context): List<TaskRecord> {
            val todayEpoch = CalendarDate.today().toEpochDay()
            return FolioDatabase.getInstance(context.applicationContext)
                .taskDao()
                .getAllTasksOnce()
                .asSequence()
                .map { it.toDomain() }
                .filter { !it.isCompleted && it.dueDateEpochDay != null && it.dueDateEpochDay <= todayEpoch }
                .sortedWith(
                    compareBy<TaskRecord> { it.dueDateEpochDay ?: Long.MAX_VALUE }
                        .thenBy { it.dueTimeMinutes ?: Int.MAX_VALUE }
                        .thenBy { it.priority.sortRank }
                        .thenByDescending { it.updatedAt }
                )
                .toList()
        }

        internal suspend fun updateWidgetInstances(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return
            val prefs = ThemePreferencesRepository(context)
            val language = runCatching { prefs.language.first() }.getOrDefault(AppLanguage.EN)
            val isLockedMode = ThemePreferencesRepository.isAppLockEnabledSync(context) ||
                runCatching { prefs.appLockEnabled.first() }.getOrDefault(false)
            val strings = stringsForLanguage(language)
            val tasks = runCatching { loadTodayAndOverdueTasks(context) }.getOrDefault(emptyList())
            val today = CalendarDate.today()

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val addTaskIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_NEW_TASK
                putExtra(EXTRA_OPEN_NEW_TASK, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val addTaskPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_ADD_TASK,
                addTaskIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val layoutRes = if (language.isRtl) {
                R.layout.widget_todays_tasks_rtl
            } else {
                R.layout.widget_todays_tasks
            }

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, layoutRes)
                views.setTextViewText(R.id.widget_title, strings.widgetTitle)
                views.setTextViewText(R.id.widget_date, strings.formatFullDayHeader(today))
                views.setTextViewText(R.id.widget_empty_text, strings.widgetEmpty)
                views.setContentDescription(R.id.widget_add_button, strings.widgetAddTaskDesc)

                views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
                views.setOnClickPendingIntent(R.id.widget_header, openAppPendingIntent)
                views.setOnClickPendingIntent(R.id.widget_empty_view, openAppPendingIntent)
                views.setOnClickPendingIntent(R.id.widget_locked_view, openAppPendingIntent)
                views.setOnClickPendingIntent(R.id.widget_add_button, addTaskPendingIntent)

                if (isLockedMode) {
                    views.setViewVisibility(R.id.widget_task_list, View.GONE)
                    views.setViewVisibility(R.id.widget_empty_view, View.GONE)
                    views.setViewVisibility(R.id.widget_locked_view, View.VISIBLE)
                    views.setTextViewText(R.id.widget_locked_title, strings.widgetLockedTitle)
                    val subtitle = if (tasks.isEmpty()) {
                        strings.widgetLockedSubtitle
                    } else {
                        "${strings.formatWidgetHiddenTaskCount(tasks.size)} · ${strings.widgetLockedSubtitle}"
                    }
                    views.setTextViewText(R.id.widget_locked_subtitle, subtitle)
                } else {
                    views.setViewVisibility(R.id.widget_locked_view, View.GONE)
                    if (tasks.isEmpty()) {
                        views.setViewVisibility(R.id.widget_task_list, View.GONE)
                        views.setViewVisibility(R.id.widget_empty_view, View.VISIBLE)
                    } else {
                        views.setViewVisibility(R.id.widget_empty_view, View.GONE)
                        views.setViewVisibility(R.id.widget_task_list, View.VISIBLE)

                        val serviceIntent = Intent(context, TodaysTasksWidgetService::class.java).apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            // Encode language so RemoteViewsService rebinds when direction changes
                            data = Uri.parse("folio://widget/$appWidgetId/${language.code}")
                        }
                        @Suppress("DEPRECATION")
                        views.setRemoteAdapter(R.id.widget_task_list, serviceIntent)
                        views.setEmptyView(R.id.widget_task_list, R.id.widget_empty_view)
                        views.setPendingIntentTemplate(R.id.widget_task_list, openAppPendingIntent)
                    }
                }

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }

            if (!isLockedMode && tasks.isNotEmpty()) {
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_task_list)
            }
        }

        internal fun isPrivacyLockEnabled(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(SECURITY_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_APP_LOCK_ENABLED, false)
        }

        internal const val SECURITY_MIRROR_PREFS = "folio_security_prefs"
        internal const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"

        fun scheduleMidnightRefresh(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, TodaysTasksWidgetProvider::class.java))
            if (ids.isEmpty()) {
                cancelMidnightRefresh(appContext)
                return
            }
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val nextMidnight = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 5)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val pendingIntent = buildMidnightPendingIntent(
                appContext,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ) ?: return

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC,
                nextMidnight,
                pendingIntent
            )
        }

        fun cancelMidnightRefresh(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val existing = buildMidnightPendingIntent(
                appContext,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
        }

        private fun buildMidnightPendingIntent(context: Context, flags: Int): PendingIntent? {
            val intent = Intent(context, TodaysTasksWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_MIDNIGHT_REFRESH
            }
            return PendingIntent.getBroadcast(context, REQUEST_CODE_MIDNIGHT, intent, flags)
        }
    }
}

class TodaysTasksWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TodaysTasksRemoteViewsFactory(applicationContext)
    }
}

private class TodaysTasksRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var tasks: List<TaskRecord> = emptyList()
    private var language: AppLanguage = AppLanguage.EN

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val token = Binder.clearCallingIdentity()
        try {
            runBlocking(Dispatchers.IO) {
                language = runCatching {
                    ThemePreferencesRepository(context).language.first()
                }.getOrDefault(AppLanguage.EN)
                val locked = TodaysTasksWidgetProvider.isPrivacyLockEnabled(context)
                tasks = if (locked) {
                    emptyList()
                } else {
                    runCatching { TodaysTasksWidgetProvider.loadTodayAndOverdueTasks(context) }
                        .getOrDefault(emptyList())
                }
            }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews {
        val itemLayout = if (language.isRtl) {
            R.layout.widget_task_item_rtl
        } else {
            R.layout.widget_task_item
        }
        val views = RemoteViews(context.packageName, itemLayout)
        val task = tasks.getOrNull(position) ?: return views
        val strings = stringsForLanguage(language)
        val todayEpoch = CalendarDate.today().toEpochDay()
        val isOverdue = task.dueDateEpochDay != null && task.dueDateEpochDay < todayEpoch

        views.setTextViewText(R.id.widget_item_title, task.title)

        val dotRes = when (task.priority) {
            TaskPriority.HIGH -> R.drawable.widget_dot_high
            TaskPriority.MEDIUM -> R.drawable.widget_dot_medium
            TaskPriority.LOW -> R.drawable.widget_dot_low
        }
        views.setImageViewResource(R.id.widget_item_priority_dot, dotRes)

        val datePart = task.dueDateEpochDay?.let { strings.formatRelativeDate(it) }.orEmpty()
        val timePart = CalendarDate.formatTimeMinutes(task.dueTimeMinutes)
        val metaText = when {
            isOverdue && timePart.isNotEmpty() -> "$datePart · $timePart"
            isOverdue -> datePart
            timePart.isNotEmpty() -> timePart
            else -> ""
        }
        if (metaText.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_item_meta, View.VISIBLE)
            views.setTextViewText(R.id.widget_item_meta, metaText)
        } else {
            views.setViewVisibility(R.id.widget_item_meta, View.GONE)
        }

        if (isOverdue) {
            views.setViewVisibility(R.id.widget_item_overdue_badge, View.VISIBLE)
            views.setTextViewText(R.id.widget_item_overdue_badge, strings.overdue)
        } else {
            views.setViewVisibility(R.id.widget_item_overdue_badge, View.GONE)
        }

        views.setOnClickFillInIntent(R.id.widget_item_root, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long =
        tasks.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
