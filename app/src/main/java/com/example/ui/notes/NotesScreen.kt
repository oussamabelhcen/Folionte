package com.example.ui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BacklinkTargetType
import com.example.data.model.NoteBacklink
import com.example.data.model.NoteRecord
import com.example.data.model.NoteTemplate
import com.example.ui.FolioUiState
import com.example.ui.components.FormattedNoteText
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras

@Composable
fun NotesScreen(
    uiState: FolioUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onToggleShowArchived: () -> Unit,
    onOpenNote: (NoteRecord) -> Unit,
    onNewNote: (Boolean) -> Unit,
    onNewNoteFromTemplate: (NoteTemplate) -> Unit,
    onOpenBacklink: (NoteBacklink) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onToggleChecklistItem: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = FolioStrings.current
    val archivedCount = uiState.allNotes.count { it.isArchived }
    var showTemplatesMenu by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Instant Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("notes_search_input"),
            placeholder = {
                Text(
                    text = strings.searchNotesPlaceholder,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Search notes",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("notes_clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search"
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            )
        )

        // Folders + Archive filter bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = uiState.selectedFolder == null && !uiState.showArchivedNotes,
                onClick = {
                    if (uiState.showArchivedNotes) onToggleShowArchived()
                    onSelectFolder(null)
                },
                label = { Text(strings.all) },
                modifier = Modifier.testTag("folder_chip_all")
            )

            uiState.availableFolders.forEach { folder ->
                FilterChip(
                    selected = uiState.selectedFolder == folder && !uiState.showArchivedNotes,
                    onClick = {
                        if (uiState.showArchivedNotes) onToggleShowArchived()
                        onSelectFolder(if (uiState.selectedFolder == folder) null else folder)
                    },
                    label = { Text(folder) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("folder_chip_${folder.lowercase()}")
                )
            }

            FilterChip(
                selected = uiState.showArchivedNotes,
                onClick = onToggleShowArchived,
                label = {
                    Text(if (archivedCount > 0) "${strings.archive} ($archivedCount)" else strings.archive)
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("notes_archive_toggle")
            )

            Box {
                FilterChip(
                    selected = showTemplatesMenu,
                    onClick = { showTemplatesMenu = true },
                    label = { Text(strings.templates) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = strings.useTemplate,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("notes_templates_dropdown_button")
                )
                DropdownMenu(
                    expanded = showTemplatesMenu,
                    onDismissRequest = { showTemplatesMenu = false }
                ) {
                    uiState.allNoteTemplates.forEach { tpl ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(tpl.name, style = MaterialTheme.typography.titleSmall)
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
                                    imageVector = if (tpl.isBuiltIn) Icons.Outlined.AutoAwesome else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showTemplatesMenu = false
                                onNewNoteFromTemplate(tpl)
                            }
                        )
                    }
                }
            }
        }

        val pinned = uiState.pinnedNotes
        val others = uiState.unpinnedNotes

        if (pinned.isEmpty() && others.isEmpty()) {
            NotesEmptyState(
                isArchivedView = uiState.showArchivedNotes,
                hasQueryOrFolder = uiState.searchQuery.isNotBlank() || uiState.selectedFolder != null,
                onResetFilters = {
                    onSearchQueryChange("")
                    onSelectFolder(null)
                    if (uiState.showArchivedNotes) onToggleShowArchived()
                },
                onNewNote = { onNewNote(false) },
                onNewChecklist = { onNewNote(true) }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columnCount = when {
                    maxWidth >= 960.dp -> 4
                    maxWidth >= 640.dp -> 3
                    else -> 2
                }

                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columnCount),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("notes_masonry_grid"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 96.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp
                ) {
                    if (pinned.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "header_pinned") {
                            SectionEyebrow(strings.pinnedHeader)
                        }
                        items(pinned, key = { it.id }) { note ->
                            NoteMasonryCard(
                                note = note,
                                onClick = { onOpenNote(note) },
                                onOpenBacklink = onOpenBacklink,
                                onTogglePin = { onTogglePin(note.id) },
                                onToggleArchive = { onToggleArchive(note.id) },
                                onToggleChecklistItem = { itemId ->
                                    onToggleChecklistItem(note.id, itemId)
                                }
                            )
                        }
                    }

                    if (others.isNotEmpty()) {
                        if (pinned.isNotEmpty() || uiState.showArchivedNotes) {
                            item(span = StaggeredGridItemSpan.FullLine, key = "header_others") {
                                SectionEyebrow(
                                    if (uiState.showArchivedNotes) strings.archivedHeader else strings.notesHeader
                                )
                            }
                        }
                        items(others, key = { it.id }) { note ->
                            NoteMasonryCard(
                                note = note,
                                onClick = { onOpenNote(note) },
                                onOpenBacklink = onOpenBacklink,
                                onTogglePin = { onTogglePin(note.id) },
                                onToggleArchive = { onToggleArchive(note.id) },
                                onToggleChecklistItem = { itemId ->
                                    onToggleChecklistItem(note.id, itemId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionEyebrow(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteMasonryCard(
    note: NoteRecord,
    onClick: () -> Unit,
    onOpenBacklink: (NoteBacklink) -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onToggleChecklistItem: (String) -> Unit
) {
    val extras = FolioThemeExtras.colors
    val cardColor = extras.noteFill(note.color)
    val borderColor = extras.noteBorder(note.color)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_card_${note.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Folder + quick Pin / Archive actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                ) {
                    Text(
                        text = note.folder,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!note.isArchived) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onTogglePin)
                                .testTag("note_pin_${note.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                                tint = if (note.isPinned) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleArchive)
                            .testTag("note_archive_${note.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (note.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                            contentDescription = if (note.isArchived) "Unarchive note" else "Archive note",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (note.title.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (note.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                FormattedNoteText(
                    rawText = note.content,
                    maxLines = 6,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            }

            if (note.checklist.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    note.checklist.take(4).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onToggleChecklistItem(item.id) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.isChecked) {
                                    Icons.Outlined.CheckBox
                                } else {
                                    Icons.Outlined.CheckBoxOutlineBlank
                                },
                                contentDescription = if (item.isChecked) "Checked" else "Unchecked",
                                tint = if (item.isChecked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = item.text.ifBlank { "Untitled item" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (item.isChecked) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (item.linkedTaskId != null) {
                                Icon(
                                    imageVector = Icons.Outlined.TaskAlt,
                                    contentDescription = "Synced to Tasks",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .size(13.dp)
                                )
                            }
                        }
                    }
                    if (note.checklist.size > 4) {
                        Text(
                            text = "+${note.checklist.size - 4} more items",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, start = 22.dp)
                        )
                    }
                }
            }

            // Due date badge, clickable backlinks + tags
            val hasMeta = note.dueDateEpochDay != null || note.backlinks.isNotEmpty() || note.tags.isNotEmpty()
            if (hasMeta) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    note.dueDateEpochDay?.let { epochDay ->
                        val cardStrings = FolioStrings.current
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Event,
                                    contentDescription = cardStrings.attachDueDate,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = cardStrings.formatRelativeDate(epochDay),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    note.backlinks.take(2).forEach { link ->
                        Surface(
                            onClick = { onOpenBacklink(link) },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (link.targetType == BacklinkTargetType.NOTE) {
                                        Icons.Outlined.Description
                                    } else {
                                        Icons.Outlined.Hub
                                    },
                                    contentDescription = "Open linked item ${link.title}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = link.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    note.tags.take(3).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesEmptyState(
    isArchivedView: Boolean,
    hasQueryOrFolder: Boolean,
    onResetFilters: () -> Unit,
    onNewNote: () -> Unit,
    onNewChecklist: () -> Unit
) {
    val strings = FolioStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isArchivedView) Icons.Outlined.Archive else Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when {
                        hasQueryOrFolder -> strings.noMatchingNotes
                        isArchivedView -> strings.archiveEmpty
                        else -> strings.captureFirstThought
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        hasQueryOrFolder -> strings.clearSearchHint
                        isArchivedView -> strings.archiveHint
                        else -> strings.emptyNotesHint
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                if (hasQueryOrFolder || isArchivedView) {
                    OutlinedButton(
                        onClick = onResetFilters,
                        modifier = Modifier.testTag("notes_reset_filters_button")
                    ) {
                        Text(strings.showAllNotes)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onNewNote,
                            modifier = Modifier.testTag("empty_new_note_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.newNote)
                        }
                        OutlinedButton(
                            onClick = onNewChecklist,
                            modifier = Modifier.testTag("empty_new_checklist_button")
                        ) {
                            Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.checklist)
                        }
                    }
                }
            }
        }
    }
}
