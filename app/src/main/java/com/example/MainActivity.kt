package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.backup.AutoBackupManager
import com.example.data.local.FolioDatabase
import com.example.data.repository.FolioRepository
import com.example.data.repository.ThemePreferencesRepository
import com.example.reminders.ReminderScheduler
import com.example.security.AppLockManager
import com.example.security.AppLockSession
import com.example.security.LocalAppLockEnabled
import com.example.ui.FolioApp
import com.example.ui.FolioViewModel
import com.example.ui.components.AppLockScreen
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.stringsForLanguage
import com.example.ui.theme.FolioTheme
import com.example.util.CalendarDate
import com.example.widget.TodaysTasksWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val backgroundAutoBackupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class MainActivity : FragmentActivity() {
    private val widgetNewTaskEvent = MutableStateFlow(0L)
    private val isAppLocked = MutableStateFlow(false)
    private val isAppLockEnabledState = MutableStateFlow(false)
    private val lockErrorMessage = MutableStateFlow<String?>(null)
    private val lockPromptEpoch = MutableStateFlow(0L)

    @Volatile
    private var isAuthPromptInFlight = false

    @Volatile
    private var currentLanguage: AppLanguage = AppLanguage.EN

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetLaunchIntent(intent)
    }

    private fun handleWidgetLaunchIntent(intent: Intent?) {
        val openNewTask = intent?.action == TodaysTasksWidgetProvider.ACTION_OPEN_NEW_TASK ||
            intent?.getBooleanExtra(TodaysTasksWidgetProvider.EXTRA_OPEN_NEW_TASK, false) == true
        if (openNewTask) {
            intent?.removeExtra(TodaysTasksWidgetProvider.EXTRA_OPEN_NEW_TASK)
            widgetNewTaskEvent.value = System.currentTimeMillis()
        }
    }

    override fun onStart() {
        super.onStart()
        val enabled = ThemePreferencesRepository.isAppLockEnabledSync(applicationContext)
        if (!enabled) {
            isAppLocked.value = false
            lockErrorMessage.value = null
            return
        }
        if (!isAuthPromptInFlight && AppLockSession.shouldLockOnForeground(appLockEnabled = true)) {
            AppLockSession.markLocked()
            isAppLocked.value = true
            lockErrorMessage.value = null
            lockPromptEpoch.value = System.currentTimeMillis()
        } else {
            AppLockSession.clearBackgroundTimestamp()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations &&
            !isAuthPromptInFlight &&
            ThemePreferencesRepository.isAppLockEnabledSync(applicationContext) &&
            AppLockSession.isUnlockedInProcess
        ) {
            AppLockSession.markBackgrounded()
        }
        if (!isChangingConfigurations) {
            val appCtx = applicationContext
            backgroundAutoBackupScope.launch {
                val db = FolioDatabase.getInstance(appCtx)
                val repo = FolioRepository(
                    noteDao = db.noteDao(),
                    taskDao = db.taskDao(),
                    mindMapDao = db.mindMapDao(),
                    noteTemplateDao = db.noteTemplateDao()
                )
                val prefs = ThemePreferencesRepository(appCtx)
                AutoBackupManager.backupIfConfigured(
                    context = appCtx,
                    repository = repo,
                    preferences = prefs
                )
            }
        }
    }

    private fun promptUnlock() {
        if (isAuthPromptInFlight) return
        val strings = stringsForLanguage(currentLanguage)
        if (!AppLockManager.canAuthenticate(this)) {
            // If user removed device PIN/biometrics in system settings while lock was enabled,
            // don't trap them permanently out of their own workspace.
            AppLockSession.markUnlocked()
            isAppLocked.value = false
            lockErrorMessage.value = null
            return
        }
        isAuthPromptInFlight = true
        lockErrorMessage.value = null
        AppLockManager.authenticate(
            activity = this,
            title = strings.appLockPromptTitle,
            subtitle = strings.appLockPromptSubtitle,
            onSuccess = {
                isAuthPromptInFlight = false
                AppLockSession.markUnlocked()
                isAppLocked.value = false
                lockErrorMessage.value = null
            },
            onFailure = {
                isAuthPromptInFlight = false
                lockErrorMessage.value = strings.appLockAuthFailed
            }
        )
    }

    private fun applyFlagSecure(enabled: Boolean) {
        isAppLockEnabledState.value = enabled
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetLaunchIntent(intent)

        // Evaluate initial lock state and FLAG_SECURE synchronously before rendering any private content
        val initialLockEnabled = ThemePreferencesRepository.isAppLockEnabledSync(applicationContext)
        applyFlagSecure(initialLockEnabled)
        if (initialLockEnabled && AppLockSession.shouldLockOnForeground(appLockEnabled = true)) {
            AppLockSession.markLocked()
            isAppLocked.value = true
            lockPromptEpoch.value = System.currentTimeMillis()
        }

        val database = FolioDatabase.getInstance(applicationContext)
        val themePreferences = ThemePreferencesRepository(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            database.taskDao().observeAllTasks().collect { tasks ->
                ReminderScheduler.sync(applicationContext, tasks)
                TodaysTasksWidgetProvider.refreshAll(applicationContext)
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            themePreferences.language.distinctUntilChanged().collect { lang ->
                currentLanguage = lang
                TodaysTasksWidgetProvider.refreshAll(applicationContext)
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            themePreferences.appLockEnabled.distinctUntilChanged().collect { enabled ->
                // Keep fast SharedPreferences mirror in sync with DataStore
                applicationContext
                    .getSharedPreferences(ThemePreferencesRepository.SECURITY_PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(ThemePreferencesRepository.KEY_APP_LOCK_ENABLED, enabled)
                    .apply()
                withContext(Dispatchers.Main) {
                    applyFlagSecure(enabled)
                }
                TodaysTasksWidgetProvider.refreshAll(applicationContext)
            }
        }

        val repository = FolioRepository(
            noteDao = database.noteDao(),
            taskDao = database.taskDao(),
            mindMapDao = database.mindMapDao(),
            noteTemplateDao = database.noteTemplateDao()
        )
        val viewModelFactory = FolioViewModel.provideFactory(
            appContext = applicationContext,
            repository = repository,
            themePreferences = themePreferences
        )

        setContent {
            val viewModel: FolioViewModel = viewModel(factory = viewModelFactory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingWidgetNewTask by widgetNewTaskEvent.collectAsStateWithLifecycle()
            val locked by isAppLocked.collectAsStateWithLifecycle()
            val appLockEnabled by isAppLockEnabledState.collectAsStateWithLifecycle()
            val lockError by lockErrorMessage.collectAsStateWithLifecycle()
            val promptEpoch by lockPromptEpoch.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = uiState.isDarkMode ?: systemDark

            LaunchedEffect(uiState.language) {
                currentLanguage = uiState.language
            }

            LaunchedEffect(locked, promptEpoch) {
                if (locked && promptEpoch > 0L) {
                    promptUnlock()
                }
            }

            LaunchedEffect(pendingWidgetNewTask, locked) {
                if (pendingWidgetNewTask > 0L && !locked) {
                    viewModel.openNewTask(prefillDate = CalendarDate.today())
                    widgetNewTaskEvent.value = 0L
                }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Granted or denied handled gracefully by ReminderReceiver */ }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            CompositionLocalProvider(LocalAppLockEnabled provides appLockEnabled) {
                FolioTheme(
                    darkTheme = isDark,
                    language = uiState.language
                ) {
                    if (locked) {
                        AppLockScreen(
                            errorMessage = lockError,
                            onUnlockClick = { promptUnlock() }
                        )
                    } else {
                        FolioApp(
                            uiState = uiState,
                            isDarkTheme = isDark,
                            viewModel = viewModel,
                            onToggleAppLock = { wantEnabled ->
                                val strings = stringsForLanguage(uiState.language)
                                if (wantEnabled && !AppLockManager.canAuthenticate(this@MainActivity)) {
                                    viewModel.showStatusMessage(strings.appLockUnavailable)
                                } else {
                                    isAuthPromptInFlight = true
                                    AppLockManager.authenticate(
                                        activity = this@MainActivity,
                                        title = strings.appLockTitle,
                                        subtitle = strings.appLockVerifyToggleSubtitle,
                                        onSuccess = {
                                            isAuthPromptInFlight = false
                                            if (wantEnabled) {
                                                AppLockSession.markUnlocked()
                                            } else {
                                                isAppLocked.value = false
                                            }
                                            applyFlagSecure(wantEnabled)
                                            viewModel.setAppLockEnabled(wantEnabled)
                                        },
                                        onFailure = {
                                            isAuthPromptInFlight = false
                                            viewModel.showStatusMessage(strings.appLockAuthFailed)
                                        }
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
