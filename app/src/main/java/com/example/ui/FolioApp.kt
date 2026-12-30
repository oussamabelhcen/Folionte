package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.WorkspaceSection
import com.example.ui.brainstorming.BrainstormingScreen
import com.example.ui.calendar.CalendarScreen
import com.example.ui.components.AutoBackupFirstLaunchDialog
import com.example.ui.components.AutoBackupRestoreDialog
import com.example.ui.components.FocusMiniTimerPill
import com.example.ui.components.FocusTimerDialog
import com.example.ui.components.QuickCaptureDialog
import com.example.ui.components.QuickCaptureMode
import com.example.ui.components.SettingsDialog
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.FolioStrings
import com.example.ui.notes.NoteEditorDialog
import com.example.ui.notes.NotesScreen
import com.example.ui.tasks.QuickAddTaskDialog
import com.example.ui.tasks.TaskEditorDialog
import com.example.ui.tasks.TasksScreen
import com.example.ui.theme.FolioThemeExtras
import com.example.util.FocusChimePlayer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolioApp(
    uiState: FolioUiState,
    isDarkTheme: Boolean,
    viewModel: FolioViewModel,
    onToggleAppLock: (Boolean) -> Unit
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var openRestoreAfterFolderPick by remember { mutableStateOf(false) }

    val backupFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        val wantRestore = openRestoreAfterFolderPick
        openRestoreAfterFolderPick = false
        if (treeUri != null) {
            viewModel.onAutoBackupFolderSelected(treeUri, openRestoreIfFound = wantRestore)
        }
    }

    val launchBackupFolderPicker: (Boolean) -> Unit = { openRestore ->
        openRestoreAfterFolderPick = openRestore
        val initialUri = uiState.autoBackup.folderUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        backupFolderPickerLauncher.launch(initialUri)
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        val message = uiState.statusBannerMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    // Play a subtle chime whenever a Pomodoro work/break session finishes
    LaunchedEffect(uiState.focusTimer.completionEventId) {
        if (uiState.focusTimer.completionEventId > 0L) {
            FocusChimePlayer.playCompletionChime()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    BackHandler(enabled = !drawerState.isOpen && uiState.activeSection != WorkspaceSection.DASHBOARD) {
        viewModel.selectSection(WorkspaceSection.DASHBOARD)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.isCtrlPressed || event.isMetaPressed) &&
                    event.key == Key.K
                ) {
                    val defaultMode = if (uiState.activeSection == WorkspaceSection.NOTES) {
                        QuickCaptureMode.NOTE
                    } else {
                        QuickCaptureMode.TASK
                    }
                    viewModel.openQuickCapture(defaultMode)
                    true
                } else {
                    false
                }
            }
    ) {
        val isWideScreen = maxWidth >= 840.dp

        if (isWideScreen) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                FolioSidebarContent(
                    uiState = uiState,
                    isDarkTheme = isDarkTheme,
                    onSelectSection = { viewModel.selectSection(it) },
                    onToggleTheme = { viewModel.toggleDarkMode(isDarkTheme) },
                    onSelectLanguage = viewModel::setLanguage,
                    onOpenSettings = viewModel::openSettings,
                    modifier = Modifier
                        .width(264.dp)
                        .fillMaxHeight()
                )
                VerticalDivider(color = FolioThemeExtras.colors.subtleDivider)
                FolioMainScaffold(
                    uiState = uiState,
                    isDarkTheme = isDarkTheme,
                    showMenuButton = false,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = {},
                    onToggleTheme = { viewModel.toggleDarkMode(isDarkTheme) },
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = FolioThemeExtras.colors.sidebarBackground,
                        modifier = Modifier.width(286.dp)
                    ) {
                        FolioSidebarContent(
                            uiState = uiState,
                            isDarkTheme = isDarkTheme,
                            onSelectSection = { section ->
                                viewModel.selectSection(section)
                                scope.launch { drawerState.close() }
                            },
                            onToggleTheme = { viewModel.toggleDarkMode(isDarkTheme) },
                            onSelectLanguage = viewModel::setLanguage,
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                viewModel.openSettings()
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            ) {
                FolioMainScaffold(
                    uiState = uiState,
                    isDarkTheme = isDarkTheme,
                    showMenuButton = true,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onToggleTheme = { viewModel.toggleDarkMode(isDarkTheme) },
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Rich Note Editor modal (with Templates, @ Backlinks & Voice Input)
    uiState.editingNote?.let { note ->
        NoteEditorDialog(
            initialNote = note,
            availableFolders = uiState.availableFolders,
            templates = uiState.allNoteTemplates,
            linkableNotes = uiState.allNotes,
            linkableBoards = uiState.mindMapBoards,
            voiceInputLanguage = uiState.voiceInputLanguage,
            onSelectVoiceInputLanguage = viewModel::setVoiceInputLanguage,
            onDraftChange = viewModel::updateEditingNoteDraft,
            onSave = viewModel::saveNote,
            onDelete = viewModel::deleteNote,
            onSaveAsTemplate = viewModel::saveNoteAsTemplate,
            onDeleteTemplate = viewModel::deleteCustomTemplate,
            onNavigateToBacklink = viewModel::openBacklink,
            onConvertChecklistItemToTask = viewModel::convertChecklistItemToTask,
            onDismiss = viewModel::closeNoteEditor
        )
    }

    // Task Editor modal
    uiState.editingTask?.let { task ->
        TaskEditorDialog(
            initialTask = task,
            isExistingTask = uiState.allTasks.any { it.id == task.id },
            voiceInputLanguage = uiState.voiceInputLanguage,
            onSelectVoiceInputLanguage = viewModel::setVoiceInputLanguage,
            onDraftChange = viewModel::updateEditingTaskDraft,
            onSave = viewModel::saveTask,
            onDelete = viewModel::deleteTask,
            onOpenSourceNote = viewModel::openSourceNoteById,
            onDismiss = viewModel::closeTaskEditor
        )
    }

    // Quick Add Task modal when clicking any date on the Calendar
    uiState.quickAddDate?.let { date ->
        QuickAddTaskDialog(
            date = date,
            onSave = viewModel::saveTask,
            onMoreOptions = { draft -> viewModel.openTaskEditor(draft) },
            onDismiss = viewModel::closeQuickAdd
        )
    }

    // Global Quick Capture command modal (Ctrl+K / Cmd+K & floating + button)
    uiState.quickCaptureMode?.let { mode ->
        QuickCaptureDialog(
            initialMode = mode,
            availableFolders = uiState.availableFolders,
            templates = uiState.allNoteTemplates,
            onSaveNote = viewModel::quickCaptureNote,
            onSaveTask = viewModel::quickCaptureTask,
            onDismiss = viewModel::closeQuickCapture
        )
    }

    // Built-in Focus Mode (Pomodoro) panel linked to active task
    if (uiState.focusTimer.isPanelExpanded) {
        FocusTimerDialog(
            state = uiState.focusTimer,
            onTogglePlayPause = viewModel::toggleFocusPlayPause,
            onReset = viewModel::resetFocusTimer,
            onSelectPhase = viewModel::selectFocusPhase,
            onUpdateDurations = viewModel::updateFocusDurations,
            onMarkTaskComplete = viewModel::markFocusedTaskComplete,
            onMinimize = viewModel::minimizeFocusPanel,
            onStopAndClose = viewModel::stopAndCloseFocus
        )
    }

    // Settings, Language, Voice Input & Automatic Backup modal
    if (uiState.isSettingsOpen) {
        SettingsDialog(
            uiState = uiState,
            isDarkTheme = isDarkTheme,
            onToggleTheme = { viewModel.toggleDarkMode(isDarkTheme) },
            onToggleAppLock = onToggleAppLock,
            onSelectLanguage = viewModel::setLanguage,
            onSelectVoiceInputLanguage = viewModel::setVoiceInputLanguage,
            onUpdateFocusDurations = viewModel::updateFocusDurations,
            onChangeBackupFolder = { launchBackupFolderPicker(false) },
            onRestoreBackup = {
                if (uiState.autoBackup.folderUri.isNullOrBlank()) {
                    launchBackupFolderPicker(true)
                } else {
                    viewModel.requestRestoreFromAutoBackupFolder()
                }
            },
            onDismiss = viewModel::closeSettings
        )
    }

    // First-launch prompt to choose an automatic backup folder (SAF)
    if (uiState.autoBackup.isLoaded &&
        !uiState.autoBackup.isPrompted &&
        uiState.autoBackup.folderUri.isNullOrBlank() &&
        uiState.pendingAutoRestore == null
    ) {
        AutoBackupFirstLaunchDialog(
            onChooseFolder = { launchBackupFolderPicker(false) },
            onSkip = viewModel::dismissFirstLaunchBackupPrompt
        )
    }

    // Restore confirmation dialog (fresh install or triggered from Settings)
    uiState.pendingAutoRestore?.let { pending ->
        AutoBackupRestoreDialog(
            pending = pending,
            onSelectFile = viewModel::selectAutoRestoreFile,
            onConfirmRestore = viewModel::restoreWorkspaceBackup,
            onDismiss = viewModel::dismissPendingAutoRestore
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolioMainScaffold(
    uiState: FolioUiState,
    isDarkTheme: Boolean,
    showMenuButton: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onToggleTheme: () -> Unit,
    viewModel: FolioViewModel,
    modifier: Modifier = Modifier
) {
    val strings = FolioStrings.current
    val sectionTitle = when (uiState.activeSection) {
        WorkspaceSection.DASHBOARD -> strings.today
        WorkspaceSection.NOTES -> strings.notes
        WorkspaceSection.TASKS -> strings.tasks
        WorkspaceSection.CALENDAR -> strings.calendar
        WorkspaceSection.BRAINSTORMING -> strings.brainstorming
    }

    val openQuickCaptureDefault = {
        val defaultMode = if (uiState.activeSection == WorkspaceSection.NOTES) {
            QuickCaptureMode.NOTE
        } else {
            QuickCaptureMode.TASK
        }
        viewModel.openQuickCapture(defaultMode)
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                navigationIcon = {
                    if (showMenuButton) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("sidebar_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open navigation sidebar"
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        onClick = openQuickCaptureDefault,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .padding(end = 4.dp)
                            .testTag("topbar_quick_capture_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = strings.quickCapture,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "⌘K",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("topbar_theme_toggle")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (isDarkTheme) strings.lightMode else strings.darkMode,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            when (uiState.activeSection) {
                WorkspaceSection.DASHBOARD -> {
                    ExtendedFloatingActionButton(
                        onClick = openQuickCaptureDefault,
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(strings.quickCapture) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_quick_capture")
                    )
                }
                WorkspaceSection.NOTES -> {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = openQuickCaptureDefault,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("fab_quick_capture")
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = strings.quickCapture)
                        }
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openNewNote(startWithChecklist = false) },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text(strings.newNote) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_note")
                        )
                    }
                }
                WorkspaceSection.TASKS -> {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = openQuickCaptureDefault,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("fab_quick_capture")
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = strings.quickCapture)
                        }
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openNewTask() },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text(strings.newTask) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_task")
                        )
                    }
                }
                WorkspaceSection.CALENDAR -> {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = openQuickCaptureDefault,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("fab_quick_capture")
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = strings.quickCapture)
                        }
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openQuickAddForDate(uiState.selectedDate) },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text(strings.addTask) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_calendar_add_task")
                        )
                    }
                }
                WorkspaceSection.BRAINSTORMING -> Unit
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = uiState.activeSection,
                transitionSpec = {
                    fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                },
                label = "workspaceSectionTransition",
                modifier = Modifier.fillMaxSize()
            ) { section ->
                when (section) {
                    WorkspaceSection.DASHBOARD -> DashboardScreen(
                        uiState = uiState,
                        onToggleTaskComplete = viewModel::toggleTaskCompletion,
                        onOpenTask = viewModel::openTaskEditor,
                        onStartFocusTask = viewModel::startFocusForTask,
                        onOpenNote = viewModel::openNoteEditor,
                        onOpenMindMapBoard = viewModel::openMindMapBoardFromDashboard,
                        onCreateNewBoard = viewModel::createMindMapBoardAndOpen,
                        onNavigateToTasks = { viewModel.selectSection(WorkspaceSection.TASKS) },
                        onNavigateToNotes = { viewModel.selectSection(WorkspaceSection.NOTES) },
                        onNavigateToMindMaps = { viewModel.selectSection(WorkspaceSection.BRAINSTORMING) },
                        onOpenQuickCaptureTask = { viewModel.openQuickCapture(QuickCaptureMode.TASK) },
                        onOpenQuickCaptureNote = { viewModel.openQuickCapture(QuickCaptureMode.NOTE) }
                    )

                    WorkspaceSection.NOTES -> NotesScreen(
                        uiState = uiState,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onSelectFolder = viewModel::selectFolder,
                        onToggleShowArchived = viewModel::toggleShowArchived,
                        onOpenNote = viewModel::openNoteEditor,
                        onNewNote = viewModel::openNewNote,
                        onNewNoteFromTemplate = viewModel::openNewNoteFromTemplate,
                        onOpenBacklink = viewModel::openBacklink,
                        onTogglePin = viewModel::toggleNotePin,
                        onToggleArchive = viewModel::toggleNoteArchive,
                        onToggleChecklistItem = viewModel::toggleChecklistItemOnCard
                    )

                    WorkspaceSection.TASKS -> TasksScreen(
                        uiState = uiState,
                        onSelectFilter = viewModel::selectTaskFilter,
                        onOpenTask = viewModel::openTaskEditor,
                        onNewTask = { viewModel.openNewTask() },
                        onToggleTaskComplete = viewModel::toggleTaskCompletion,
                        onToggleSubtask = viewModel::toggleSubtask,
                        onOpenSourceNote = viewModel::openSourceNoteById,
                        onStartFocusTask = viewModel::startFocusForTask
                    )

                    WorkspaceSection.CALENDAR -> CalendarScreen(
                        uiState = uiState,
                        onSelectViewMode = viewModel::selectCalendarViewMode,
                        onNavigateStep = viewModel::navigateCalendarStep,
                        onJumpToToday = viewModel::jumpCalendarToToday,
                        onDateClicked = { date -> viewModel.selectCalendarDate(date, openQuickAdd = true) },
                        onQuickAddForDate = viewModel::openQuickAddForDate,
                        onOpenTask = viewModel::openTaskEditor,
                        onToggleTaskComplete = viewModel::toggleTaskCompletion,
                        onOpenNote = viewModel::openNoteEditor
                    )

                    WorkspaceSection.BRAINSTORMING -> BrainstormingScreen(
                        uiState = uiState,
                        isDarkTheme = isDarkTheme,
                        onEnsureInitialBoard = viewModel::ensureInitialMindMapBoard,
                        onSelectBoard = viewModel::selectMindMapBoard,
                        onCreateBoard = viewModel::createMindMapBoard,
                        onRenameBoard = viewModel::renameMindMapBoard,
                        onDuplicateBoard = viewModel::duplicateMindMapBoard,
                        onDeleteBoard = viewModel::deleteMindMapBoard,
                        onSelectNode = viewModel::selectMindMapNode,
                        onStartInlineEdit = viewModel::startMindMapInlineEdit,
                        onCommitInlineEdit = viewModel::commitMindMapInlineEdit,
                        onAddChild = viewModel::addMindMapChild,
                        onAddSibling = viewModel::addMindMapSibling,
                        onChangeBranchColor = viewModel::changeMindMapNodeColor,
                        onChangeNodeStatus = viewModel::updateMindMapNodeStatus,
                        onSaveNodeAttachments = viewModel::updateMindMapNodeAttachments,
                        onToggleCollapse = viewModel::toggleMindMapNodeCollapse,
                        onDeleteNode = viewModel::deleteMindMapNode,
                        onMoveNode = viewModel::moveMindMapNode,
                        onToggleLayoutDirection = viewModel::toggleMindMapLayoutDirection,
                        onRunAutoLayout = viewModel::runMindMapAutoLayout,
                        onConvertNodeToTask = viewModel::convertMindMapNodeToTask,
                        onExportAsNote = viewModel::exportActiveMindMapAsNote,
                        onShowMessage = viewModel::showStatusMessage
                    )
                }
            }

            // Compact Quick Capture Bolt button on Brainstorming (clearly distinct from Mind Map "+" add-child buttons)
            if (uiState.activeSection == WorkspaceSection.BRAINSTORMING) {
                SmallFloatingActionButton(
                    onClick = openQuickCaptureDefault,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 88.dp)
                        .testTag("fab_quick_capture")
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = strings.quickCapture)
                }
            }

            // Compact Floating Mini-Timer Pill at bottom-right whenever a Focus session is active & minimized
            if (uiState.focusTimer.isActiveSession && !uiState.focusTimer.isPanelExpanded) {
                val miniBottomOffset = when (uiState.activeSection) {
                    WorkspaceSection.DASHBOARD -> 88.dp
                    WorkspaceSection.BRAINSTORMING -> 76.dp
                    WorkspaceSection.NOTES, WorkspaceSection.TASKS, WorkspaceSection.CALENDAR -> 144.dp
                }
                FocusMiniTimerPill(
                    state = uiState.focusTimer,
                    onExpand = viewModel::expandFocusPanel,
                    onTogglePlayPause = viewModel::toggleFocusPlayPause,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = miniBottomOffset)
                )
            }
        }
    }
}

@Composable
private fun FolioSidebarContent(
    uiState: FolioUiState,
    isDarkTheme: Boolean,
    onSelectSection: (WorkspaceSection) -> Unit,
    onToggleTheme: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = FolioThemeExtras.colors
    val strings = FolioStrings.current

    Column(
        modifier = modifier
            .background(extras.sidebarBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "F",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Column {
                Text(
                    text = "Folio",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.appSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = strings.workspaceLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )

        SidebarNavItem(
            label = strings.dashboard,
            selectedIcon = Icons.Filled.Dashboard,
            unselectedIcon = Icons.Outlined.Dashboard,
            selected = uiState.activeSection == WorkspaceSection.DASHBOARD,
            badgeText = strings.today,
            onClick = { onSelectSection(WorkspaceSection.DASHBOARD) },
            testTagName = "nav_item_dashboard"
        )

        SidebarNavItem(
            label = strings.notes,
            selectedIcon = Icons.Filled.Description,
            unselectedIcon = Icons.Outlined.Description,
            selected = uiState.activeSection == WorkspaceSection.NOTES,
            badgeText = uiState.activeNoteCount.takeIf { it > 0 }?.toString(),
            onClick = { onSelectSection(WorkspaceSection.NOTES) },
            testTagName = "nav_item_notes"
        )

        SidebarNavItem(
            label = strings.tasks,
            selectedIcon = Icons.Filled.CheckCircle,
            unselectedIcon = Icons.Outlined.CheckCircle,
            selected = uiState.activeSection == WorkspaceSection.TASKS,
            badgeText = uiState.activeTaskCount.takeIf { it > 0 }?.toString(),
            onClick = { onSelectSection(WorkspaceSection.TASKS) },
            testTagName = "nav_item_tasks"
        )

        SidebarNavItem(
            label = strings.calendar,
            selectedIcon = Icons.Filled.CalendarMonth,
            unselectedIcon = Icons.Outlined.CalendarMonth,
            selected = uiState.activeSection == WorkspaceSection.CALENDAR,
            badgeText = null,
            onClick = { onSelectSection(WorkspaceSection.CALENDAR) },
            testTagName = "nav_item_calendar"
        )

        SidebarNavItem(
            label = strings.brainstorming,
            selectedIcon = Icons.Filled.Hub,
            unselectedIcon = Icons.Outlined.Hub,
            selected = uiState.activeSection == WorkspaceSection.BRAINSTORMING,
            badgeText = uiState.mindMapBoards.size.takeIf { it > 0 }?.toString(),
            onClick = { onSelectSection(WorkspaceSection.BRAINSTORMING) },
            testTagName = "nav_item_brainstorming"
        )

        Spacer(modifier = Modifier.weight(1f))

        HorizontalDivider(color = extras.subtleDivider)
        Spacer(modifier = Modifier.height(10.dp))

        // Sidebar Footer Language Switcher (EN / FR / AR)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AppLanguage.entries.forEach { lang ->
                val selected = uiState.language == lang
                Surface(
                    onClick = { onSelectLanguage(lang) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sidebar_lang_${lang.code}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = lang.shortCode,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Settings, Cloud Sync & JSON Backup/Restore button
        Surface(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sidebar_settings_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = strings.settings,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.settings,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.settingsSidebarSub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Light / Dark Mode Toggle Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onToggleTheme)
                .testTag("sidebar_theme_toggle")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isDarkTheme) strings.darkMode else strings.lightMode,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = isDarkTheme,
                    onCheckedChange = { onToggleTheme() }
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    badgeText: String?,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (selected) selectedIcon else unselectedIcon,
                    contentDescription = label,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            if (badgeText != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
