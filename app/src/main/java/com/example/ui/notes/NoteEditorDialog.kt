package com.example.ui.notes

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BacklinkTargetType
import com.example.data.model.ChecklistItem
import com.example.data.model.MindMapBoard
import com.example.data.model.NoteBacklink
import com.example.data.model.NoteColor
import com.example.data.model.NoteRecord
import com.example.data.model.NoteTemplate
import com.example.data.model.TaskPriority
import com.example.security.SyncDialogSecureFlag
import com.example.ui.components.FolioDatePickerDialog
import com.example.ui.components.FolioTimePickerDialog
import com.example.ui.components.FormattedNoteText
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate
import com.example.util.NotePdfExporter
import com.example.util.VoiceInputHelper
import com.example.util.VoiceInputLanguage
import com.example.util.rememberVoiceInputLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TRAILING_MENTION_REGEX = Regex("(?:^|\\s)@([^\\s@]*)$")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteEditorDialog(
    initialNote: NoteRecord,
    availableFolders: List<String>,
    templates: List<NoteTemplate>,
    linkableNotes: List<NoteRecord>,
    linkableBoards: List<MindMapBoard>,
    voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.EN_US,
    onSelectVoiceInputLanguage: (VoiceInputLanguage) -> Unit = {},
    onDraftChange: (NoteRecord) -> Unit = {},
    onSave: (NoteRecord) -> Unit,
    onDelete: (String) -> Unit,
    onSaveAsTemplate: (String, NoteRecord) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onNavigateToBacklink: (NoteBacklink) -> Unit,
    onConvertChecklistItemToTask: (
        note: NoteRecord,
        itemId: String,
        dueDateEpochDay: Long?,
        dueTimeMinutes: Int?,
        priority: TaskPriority
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialNote.id) { mutableStateOf(initialNote) }
    val latestDraft by rememberUpdatedState(draft)
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)

    LaunchedEffect(initialNote.checklist) {
        if (initialNote.checklist != draft.checklist) {
            draft = draft.copy(checklist = initialNote.checklist)
        }
    }
    LaunchedEffect(draft) {
        latestOnDraftChange(draft)
    }
    DisposableEffect(initialNote.id) {
        onDispose {
            latestOnDraftChange(latestDraft)
        }
    }
    var isPreviewMode by remember { mutableStateOf(false) }
    var newTagText by remember { mutableStateOf("") }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showNoteDatePicker by remember { mutableStateOf(false) }
    var showNoteTimePicker by remember { mutableStateOf(false) }
    var showTemplateMenu by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showManualLinkPicker by remember { mutableStateOf(false) }
    var manualLinkQuery by remember { mutableStateOf("") }
    var syncDialogItem by remember { mutableStateOf<ChecklistItem?>(null) }
    var showPdfMenu by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var showVoiceLanguageMenu by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = FolioStrings.current
    val extras = FolioThemeExtras.colors
    val animatedBg by animateColorAsState(
        targetValue = extras.noteFill(draft.color),
        label = "noteEditorBg"
    )

    val cleanedDraft: () -> NoteRecord = {
        draft.copy(checklist = draft.checklist.filter { it.text.isNotBlank() || it.linkedTaskId != null })
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExportingPdf = true
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        NotePdfExporter.exportToStream(
                            context = context,
                            note = cleanedDraft(),
                            language = strings.language,
                            outputStream = stream
                        )
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            isExportingPdf = false
            snackbarHostState.showSnackbar(
                if (ok) strings.exportPdfSuccess else strings.exportPdfFailed
            )
        }
    }

    val launchVoiceInput = rememberVoiceInputLauncher(
        strings = strings,
        voiceLanguage = voiceInputLanguage,
        onTextRecognized = { spoken ->
            isPreviewMode = false
            draft = draft.copy(
                content = VoiceInputHelper.appendSpokenText(draft.content, spoken)
            )
        },
        onUnavailable = {
            scope.launch { snackbarHostState.showSnackbar(strings.voiceInputUnavailable) }
        },
        onNoMatch = {
            scope.launch { snackbarHostState.showSnackbar(strings.voiceInputNoMatch) }
        }
    )

    val saveAndClose = {
        onSave(cleanedDraft())
    }

    // Detect active `@` mention query at end of body text
    val activeMentionMatch = remember(draft.content, isPreviewMode) {
        if (isPreviewMode) null else TRAILING_MENTION_REGEX.find(draft.content)
    }
    val mentionQuery = activeMentionMatch?.groupValues?.getOrNull(1)
    val showMentionAutocomplete = !isPreviewMode && (mentionQuery != null || showManualLinkPicker)
    val effectiveLinkQuery = (mentionQuery ?: manualLinkQuery).trim().lowercase()

    val matchingNotes = remember(linkableNotes, draft.id, effectiveLinkQuery) {
        linkableNotes.filter { note ->
            note.id != draft.id && !note.isArchived && (
                effectiveLinkQuery.isEmpty() ||
                    note.title.lowercase().contains(effectiveLinkQuery) ||
                    note.folder.lowercase().contains(effectiveLinkQuery)
                )
        }.take(5)
    }
    val matchingBoards = remember(linkableBoards, effectiveLinkQuery) {
        linkableBoards.filter { board ->
            effectiveLinkQuery.isEmpty() || board.title.lowercase().contains(effectiveLinkQuery)
        }.take(5)
    }

    fun insertBacklink(targetId: String, targetType: BacklinkTargetType, rawTitle: String) {
        val displayTitle = rawTitle.ifBlank {
            if (targetType == BacklinkTargetType.NOTE) "Untitled note" else "Mind Map"
        }
        val token = "@[$displayTitle] "
        val updatedContent = if (activeMentionMatch != null) {
            val matchStart = activeMentionMatch.range.first
            val leadingSpace = if (draft.content[matchStart].isWhitespace()) draft.content[matchStart].toString() else ""
            draft.content.substring(0, matchStart) + leadingSpace + token
        } else {
            val needsSpace = draft.content.isNotEmpty() && !draft.content.last().isWhitespace()
            draft.content + (if (needsSpace) " " else "") + token
        }
        val newBacklink = NoteBacklink(
            targetId = targetId,
            targetType = targetType,
            title = displayTitle
        )
        val updatedBacklinks = (draft.backlinks.filterNot {
            it.targetId == targetId && it.targetType == targetType
        }) + newBacklink
        draft = draft.copy(
            content = updatedContent,
            backlinks = updatedBacklinks
        )
        showManualLinkPicker = false
        manualLinkQuery = ""
    }

    Dialog(
        onDismissRequest = saveAndClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        SyncDialogSecureFlag()
        BackHandler(onBack = saveAndClose)

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(animatedBg),
            color = animatedBg
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                // Top Editorial Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = saveAndClose,
                        modifier = Modifier.testTag("note_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Save and close note"
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(
                                onClick = { showPdfMenu = true },
                                enabled = !isExportingPdf,
                                modifier = Modifier.testTag("note_editor_export_pdf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = strings.exportPdf,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showPdfMenu,
                                onDismissRequest = { showPdfMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.savePdf) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showPdfMenu = false
                                        savePdfLauncher.launch(NotePdfExporter.suggestedFilename(cleanedDraft()))
                                    },
                                    modifier = Modifier.testTag("note_editor_save_pdf_item")
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.sharePdf) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showPdfMenu = false
                                        scope.launch {
                                            isExportingPdf = true
                                            val result = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val snapshot = cleanedDraft()
                                                    val uri = NotePdfExporter.exportToShareableUri(
                                                        context = context,
                                                        note = snapshot,
                                                        language = strings.language
                                                    )
                                                    NotePdfExporter.buildShareIntent(context, uri, snapshot, strings)
                                                }
                                            }
                                            isExportingPdf = false
                                            result.onSuccess { shareIntent ->
                                                runCatching { context.startActivity(shareIntent) }
                                                    .onFailure {
                                                        snackbarHostState.showSnackbar(strings.exportPdfFailed)
                                                    }
                                            }.onFailure {
                                                snackbarHostState.showSnackbar(strings.exportPdfFailed)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("note_editor_share_pdf_item")
                                )
                            }
                        }
                        IconButton(
                            onClick = { showSaveTemplateDialog = true },
                            modifier = Modifier.testTag("note_editor_save_template_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkAdd,
                                contentDescription = "Save note as reusable template",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { draft = draft.copy(isPinned = !draft.isPinned) },
                            modifier = Modifier.testTag("note_editor_pin_button")
                        ) {
                            Icon(
                                imageVector = if (draft.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (draft.isPinned) "Unpin" else "Pin",
                                tint = if (draft.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { draft = draft.copy(isArchived = !draft.isArchived) },
                            modifier = Modifier.testTag("note_editor_archive_button")
                        ) {
                            Icon(
                                imageVector = if (draft.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = if (draft.isArchived) "Unarchive" else "Archive",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDelete(draft.id) },
                            modifier = Modifier.testTag("note_editor_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete note",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        IconButton(
                            onClick = saveAndClose,
                            modifier = Modifier.testTag("note_editor_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Save note",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                // Main Scrollable Editor Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Folder, Use Template, & Note Due Date Smart Sync Chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = true,
                            onClick = { showFolderDialog = true },
                            label = { Text(draft.folder) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = "Select folder",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("note_editor_folder_chip")
                        )

                        // Notion-style "Use Template" Dropdown
                        Box {
                            FilterChip(
                                selected = showTemplateMenu,
                                onClick = { showTemplateMenu = true },
                                label = { Text(strings.useTemplate) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = strings.useTemplate,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("note_editor_use_template_chip")
                            )

                            DropdownMenu(
                                expanded = showTemplateMenu,
                                onDismissRequest = { showTemplateMenu = false }
                            ) {
                                val builtIns = templates.filter { it.isBuiltIn }
                                val customs = templates.filterNot { it.isBuiltIn }

                                builtIns.forEach { tpl ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = tpl.name,
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                if (tpl.description.isNotBlank()) {
                                                    Text(
                                                        text = tpl.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            draft = draft.copy(
                                                title = tpl.title,
                                                content = tpl.content,
                                                folder = tpl.folder,
                                                tags = (draft.tags + tpl.tags).distinct(),
                                                color = tpl.color,
                                                checklist = tpl.checklistItems.map { ChecklistItem(text = it) }
                                            )
                                            showTemplateMenu = false
                                            isPreviewMode = false
                                        }
                                    )
                                }

                                if (customs.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    customs.forEach { tpl ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = tpl.name,
                                                        style = MaterialTheme.typography.titleSmall
                                                    )
                                                    Text(
                                                        text = "Custom template · ${tpl.folder}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Description,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { onDeleteTemplate(tpl.id) }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = "Delete template ${tpl.name}",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            },
                                            onClick = {
                                                draft = draft.copy(
                                                    title = tpl.title,
                                                    content = tpl.content,
                                                    folder = tpl.folder,
                                                    tags = (draft.tags + tpl.tags).distinct(),
                                                    color = tpl.color,
                                                    checklist = tpl.checklistItems.map { ChecklistItem(text = it) }
                                                )
                                                showTemplateMenu = false
                                                isPreviewMode = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        FilterChip(
                            selected = draft.dueDateEpochDay != null,
                            onClick = { showNoteDatePicker = true },
                            label = {
                                Text(
                                    draft.dueDateEpochDay?.let { day ->
                                        val datePart = strings.formatRelativeDate(day)
                                        val timePart = CalendarDate.formatTimeMinutes(draft.dueTimeMinutes)
                                        if (timePart.isNotEmpty()) "$datePart · $timePart" else datePart
                                    } ?: strings.attachDueDate
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Event,
                                    contentDescription = strings.attachDueDate,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("note_editor_due_date_chip")
                        )

                        if (draft.dueDateEpochDay != null) {
                            FilterChip(
                                selected = draft.dueTimeMinutes != null,
                                onClick = { showNoteTimePicker = true },
                                label = {
                                    Text(
                                        draft.dueTimeMinutes?.let { CalendarDate.formatTimeMinutes(it) } ?: strings.addTime
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = strings.addTime,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }

                    // Title Input
                    BasicTextField(
                        value = draft.title,
                        onValueChange = { draft = draft.copy(title = it) },
                        textStyle = MaterialTheme.typography.headlineMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_editor_title_input"),
                        decorationBox = { inner ->
                            if (draft.title.isEmpty()) {
                                Text(
                                    text = strings.untitledNote,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                            inner()
                        }
                    )

                    // Notion-style Formatting Bar (H1, H2, Bold, Bullet, @ Link, Preview)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FormatChipButton(
                            label = "H1",
                            icon = Icons.Outlined.Title,
                            onClick = {
                                val prefix = if (draft.content.isEmpty() || draft.content.endsWith("\n")) "# " else "\n# "
                                draft = draft.copy(content = draft.content + prefix)
                                isPreviewMode = false
                            }
                        )
                        FormatChipButton(
                            label = "H2",
                            icon = Icons.Outlined.Title,
                            onClick = {
                                val prefix = if (draft.content.isEmpty() || draft.content.endsWith("\n")) "## " else "\n## "
                                draft = draft.copy(content = draft.content + prefix)
                                isPreviewMode = false
                            }
                        )
                        FormatChipButton(
                            label = "Bold",
                            icon = Icons.Outlined.FormatBold,
                            onClick = {
                                draft = draft.copy(content = draft.content + "**bold**")
                                isPreviewMode = false
                            }
                        )
                        FormatChipButton(
                            label = "Bullet",
                            icon = Icons.Outlined.FormatListBulleted,
                            onClick = {
                                val prefix = if (draft.content.isEmpty() || draft.content.endsWith("\n")) "- " else "\n- "
                                draft = draft.copy(content = draft.content + prefix)
                                isPreviewMode = false
                            }
                        )
                        FilterChip(
                            selected = showManualLinkPicker || mentionQuery != null,
                            onClick = {
                                isPreviewMode = false
                                showManualLinkPicker = !showManualLinkPicker
                                manualLinkQuery = ""
                            },
                            label = { Text(strings.linkItem) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AlternateEmail,
                                    contentDescription = strings.linkItem,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("note_editor_link_item_button")
                        )
                        FilterChip(
                            selected = false,
                            onClick = launchVoiceInput,
                            label = { Text("${strings.voiceInput} (${voiceInputLanguage.shortBadge})") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = strings.voiceInput,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("note_editor_voice_button")
                        )
                        Box {
                            FilterChip(
                                selected = showVoiceLanguageMenu,
                                onClick = { showVoiceLanguageMenu = true },
                                label = { Text(voiceInputLanguage.shortBadge) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Language,
                                        contentDescription = strings.voiceInputLanguageLabel,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("note_editor_voice_lang_button")
                            )
                            DropdownMenu(
                                expanded = showVoiceLanguageMenu,
                                onDismissRequest = { showVoiceLanguageMenu = false }
                            ) {
                                VoiceInputLanguage.entries.forEach { lang ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${lang.nativeLabel} (${lang.localeTag})")
                                        },
                                        leadingIcon = {
                                            if (lang == voiceInputLanguage) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        },
                                        onClick = {
                                            onSelectVoiceInputLanguage(lang)
                                            showVoiceLanguageMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        FilterChip(
                            selected = isPreviewMode,
                            onClick = { isPreviewMode = !isPreviewMode },
                            label = { Text(if (isPreviewMode) strings.edit else strings.preview) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isPreviewMode) Icons.Outlined.Edit else Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("note_editor_preview_toggle")
                        )
                    }

                    // Body Editor or Formatted Preview
                    if (isPreviewMode) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(14.dp)) {
                                if (draft.content.isBlank()) {
                                    Text(
                                        text = strings.untitledNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FormattedNoteText(rawText = draft.content)
                                }
                            }
                        }
                    } else {
                        BasicTextField(
                            value = draft.content,
                            onValueChange = { draft = draft.copy(content = it) },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_editor_body_input"),
                            decorationBox = { inner ->
                                Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                    if (draft.content.isEmpty()) {
                                        Text(
                                            text = strings.bodyPlaceholder,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                    }

                    // Inline @ Mention / Link Item Autocomplete Panel
                    if (showMentionAutocomplete) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_backlink_autocomplete")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AlternateEmail,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (mentionQuery != null) "Link to @$mentionQuery" else "Link a Note or Mind Map",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            showManualLinkPicker = false
                                            manualLinkQuery = ""
                                            if (activeMentionMatch != null) {
                                                draft = draft.copy(
                                                    content = draft.content.removeRange(activeMentionMatch.range)
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Close link menu",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (mentionQuery == null) {
                                    OutlinedTextField(
                                        value = manualLinkQuery,
                                        onValueChange = { manualLinkQuery = it },
                                        placeholder = { Text("Filter notes or mind maps…") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (matchingNotes.isEmpty() && matchingBoards.isEmpty()) {
                                    Text(
                                        text = "No matching notes or mind map boards found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                } else {
                                    if (matchingNotes.isNotEmpty()) {
                                        Text(
                                            text = "NOTES",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        matchingNotes.forEach { targetNote ->
                                            BacklinkCandidateRow(
                                                icon = Icons.Outlined.Description,
                                                title = targetNote.title.ifBlank { "Untitled note" },
                                                subtitle = targetNote.folder,
                                                onClick = {
                                                    insertBacklink(
                                                        targetId = targetNote.id,
                                                        targetType = BacklinkTargetType.NOTE,
                                                        rawTitle = targetNote.title
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    if (matchingBoards.isNotEmpty()) {
                                        Text(
                                            text = "MIND MAPS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        matchingBoards.forEach { board ->
                                            BacklinkCandidateRow(
                                                icon = Icons.Outlined.Hub,
                                                title = board.title,
                                                subtitle = "${board.nodes.size} nodes",
                                                onClick = {
                                                    insertBacklink(
                                                        targetId = board.id,
                                                        targetType = BacklinkTargetType.MIND_MAP,
                                                        rawTitle = board.title
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Clickable Styled Backlink Pills (Navigate directly to linked Note or Mind Map)
                    if (draft.backlinks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.linkedItemsHeader,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                draft.backlinks.forEach { link ->
                                    BacklinkChipPill(
                                        link = link,
                                        onClick = {
                                            onSave(cleanedDraft())
                                            onNavigateToBacklink(link)
                                        },
                                        onRemove = {
                                            draft = draft.copy(
                                                backlinks = draft.backlinks.filterNot {
                                                    it.targetId == link.targetId && it.targetType == link.targetType
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    // Interactive Checklist with Smart Sync to Tasks
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.checklistAndSmartSync,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                draft = draft.copy(
                                    checklist = draft.checklist + ChecklistItem(text = "")
                                )
                            },
                            modifier = Modifier.testTag("note_add_checklist_item_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.addItem)
                        }
                    }

                    if (draft.checklist.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            draft.checklist.forEach { item ->
                                ChecklistEditorRow(
                                    item = item,
                                    onCheckedChange = { checked ->
                                        draft = draft.copy(
                                            checklist = draft.checklist.map {
                                                if (it.id == item.id) it.copy(isChecked = checked) else it
                                            }
                                        )
                                    },
                                    onTextChange = { text ->
                                        draft = draft.copy(
                                            checklist = draft.checklist.map {
                                                if (it.id == item.id) it.copy(text = text) else it
                                            }
                                        )
                                    },
                                    onSyncToTask = { syncDialogItem = item },
                                    onRemove = {
                                        draft = draft.copy(
                                            checklist = draft.checklist.filterNot { it.id == item.id }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    // Tags section
                    Text(
                        text = strings.tagsHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (draft.tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            draft.tags.forEach { tag ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        draft = draft.copy(tags = draft.tags.filterNot { it == tag })
                                    },
                                    label = { Text("#$tag") },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove tag $tag",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newTagText,
                            onValueChange = { newTagText = it },
                            placeholder = { Text("Add tag (e.g. design, Q1)") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Tag, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val cleaned = newTagText.trim().removePrefix("#")
                                    if (cleaned.isNotEmpty() && cleaned !in draft.tags) {
                                        draft = draft.copy(tags = draft.tags + cleaned)
                                    }
                                    newTagText = ""
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("note_editor_tag_input")
                        )
                        TextButton(
                            onClick = {
                                val cleaned = newTagText.trim().removePrefix("#")
                                if (cleaned.isNotEmpty() && cleaned !in draft.tags) {
                                    draft = draft.copy(tags = draft.tags + cleaned)
                                }
                                newTagText = ""
                            },
                            modifier = Modifier.testTag("note_editor_add_tag_button")
                        ) {
                            Text("Add")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Bottom Color Picker Strip
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoteColor.entries.forEach { noteColor ->
                        val isSelected = draft.color == noteColor
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(extras.noteFill(noteColor))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.2.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        extras.noteBorder(noteColor)
                                    },
                                    shape = CircleShape
                                )
                                .clickable { draft = draft.copy(color = noteColor) }
                                .testTag("note_color_${noteColor.key}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "${noteColor.label} selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 64.dp)
            )
            }
        }
    }

    if (showSaveTemplateDialog) {
        SaveNoteAsTemplateDialog(
            defaultName = draft.title.ifBlank { "Custom Template" },
            onConfirm = { name ->
                onSaveAsTemplate(name, cleanedDraft())
                showSaveTemplateDialog = false
            },
            onDismiss = { showSaveTemplateDialog = false }
        )
    }

    if (showFolderDialog) {
        FolderPickerDialog(
            currentFolder = draft.folder,
            availableFolders = availableFolders,
            onSelect = { folder ->
                draft = draft.copy(folder = folder)
                showFolderDialog = false
            },
            onDismiss = { showFolderDialog = false }
        )
    }

    if (showNoteDatePicker) {
        FolioDatePickerDialog(
            initialEpochDay = draft.dueDateEpochDay,
            onDateSelected = { epochDay ->
                draft = draft.copy(dueDateEpochDay = epochDay)
            },
            onClear = {
                draft = draft.copy(dueDateEpochDay = null, dueTimeMinutes = null)
            },
            onDismiss = { showNoteDatePicker = false }
        )
    }

    if (showNoteTimePicker) {
        FolioTimePickerDialog(
            initialTimeMinutes = draft.dueTimeMinutes,
            onTimeSelected = { mins ->
                draft = draft.copy(dueTimeMinutes = mins)
            },
            onClear = {
                draft = draft.copy(dueTimeMinutes = null)
            },
            onDismiss = { showNoteTimePicker = false }
        )
    }

    syncDialogItem?.let { itemToSync ->
        ConvertChecklistToTaskDialog(
            item = itemToSync,
            onConfirm = { dueDate, dueTime, priority ->
                onConvertChecklistItemToTask(draft, itemToSync.id, dueDate, dueTime, priority)
                syncDialogItem = null
            },
            onDismiss = { syncDialogItem = null }
        )
    }
}

@Composable
private fun BacklinkCandidateRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BacklinkChipPill(
    link: NoteBacklink,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("backlink_chip_${link.targetId}")
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (link.targetType == BacklinkTargetType.NOTE) {
                    Icons.Outlined.Description
                } else {
                    Icons.Outlined.Hub
                },
                contentDescription = if (link.targetType == BacklinkTargetType.NOTE) "Linked note" else "Linked mind map",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = link.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open ${link.title}",
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                modifier = Modifier.size(13.dp)
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove link to ${link.title}",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SaveNoteAsTemplateDialog(
    defaultName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(defaultName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as Reusable Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Reuse this note's structure, tags, and checklist whenever you create a new note.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_template_name_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim().ifBlank { "Custom Template" }) },
                modifier = Modifier.testTag("confirm_save_template_button")
            ) {
                Text("Save Template")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun FormatChipButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ChecklistEditorRow(
    item: ChecklistItem,
    onCheckedChange: (Boolean) -> Unit,
    onTextChange: (String) -> Unit,
    onSyncToTask: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = item.isChecked,
                    onCheckedChange = onCheckedChange
                )
                BasicTextField(
                    value = item.text,
                    onValueChange = onTextChange,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = if (item.isChecked) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    decorationBox = { inner ->
                        if (item.text.isEmpty()) {
                            Text(
                                text = "Checklist item…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                        inner()
                    }
                )
                IconButton(
                    onClick = onSyncToTask,
                    modifier = Modifier.testTag("checklist_sync_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TaskAlt,
                        contentDescription = "Convert checklist item to scheduled task",
                        tint = if (item.linkedTaskId != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Remove checklist item",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (item.linkedTaskId != null || item.dueDateEpochDay != null) {
                Row(
                    modifier = Modifier
                        .padding(start = 46.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSyncToTask),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = buildString {
                                append("Synced Task")
                                item.dueDateEpochDay?.let {
                                    append(" · ")
                                    append(CalendarDate.formatRelativeDate(it))
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderPickerDialog(
    currentFolder: String,
    availableFolders: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var customFolder by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to Folder / Notebook") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                availableFolders.forEach { folder ->
                    Surface(
                        onClick = { onSelect(folder) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (folder == currentFolder) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = folder,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (folder == currentFolder) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customFolder,
                    onValueChange = { customFolder = it },
                    placeholder = { Text("New folder name…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = customFolder.trim()
                    if (trimmed.isNotEmpty()) onSelect(trimmed) else onDismiss()
                }
            ) {
                Text(if (customFolder.isNotBlank()) "Create & Move" else "Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConvertChecklistToTaskDialog(
    item: ChecklistItem,
    onConfirm: (dueDateEpochDay: Long?, dueTimeMinutes: Int?, priority: TaskPriority) -> Unit,
    onDismiss: () -> Unit
) {
    var dueDate by remember { mutableStateOf(item.dueDateEpochDay ?: CalendarDate.today().toEpochDay()) }
    var dueTime by remember { mutableStateOf(item.dueTimeMinutes) }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync to Scheduled Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = item.text.ifBlank { "Untitled checklist item" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "This item will appear in Tasks and Calendar with a link back to this note.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = true,
                        onClick = { showDatePicker = true },
                        label = { Text(CalendarDate.formatRelativeDate(dueDate)) },
                        leadingIcon = { Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = dueTime != null,
                        onClick = { showTimePicker = true },
                        label = { Text(dueTime?.let { CalendarDate.formatTimeMinutes(it) } ?: "Add time") },
                        leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                Text("Priority", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(dueDate, dueTime, priority) },
                modifier = Modifier.testTag("confirm_sync_task_button")
            ) {
                Text("Sync Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        FolioDatePickerDialog(
            initialEpochDay = dueDate,
            onDateSelected = { dueDate = it },
            onDismiss = { showDatePicker = false }
        )
    }
    if (showTimePicker) {
        FolioTimePickerDialog(
            initialTimeMinutes = dueTime,
            onTimeSelected = { dueTime = it },
            onClear = { dueTime = null },
            onDismiss = { showTimePicker = false }
        )
    }
}
