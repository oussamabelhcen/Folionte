package com.example.ui.brainstorming

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.model.BranchColor
import com.example.data.model.MindMapNode
import com.example.data.model.NodeStatus
import com.example.data.model.TaskPriority
import com.example.ui.FolioUiState
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BrainstormingScreen(
    uiState: FolioUiState,
    isDarkTheme: Boolean,
    onEnsureInitialBoard: () -> Unit,
    onSelectBoard: (String) -> Unit,
    onCreateBoard: (String) -> Unit,
    onRenameBoard: (String, String) -> Unit,
    onDuplicateBoard: (String) -> Unit,
    onDeleteBoard: (String) -> Unit,
    onSelectNode: (String?) -> Unit,
    onStartInlineEdit: (String) -> Unit,
    onCommitInlineEdit: (String, String) -> Unit,
    onAddChild: (String?) -> Unit,
    onAddSibling: (String) -> Unit,
    onChangeBranchColor: (String, BranchColor) -> Unit,
    onChangeNodeStatus: (String, NodeStatus) -> Unit,
    onSaveNodeAttachments: (String, NodeStatus, String?, String?) -> Unit,
    onToggleCollapse: (String) -> Unit,
    onDeleteNode: (String) -> Unit,
    onMoveNode: (String, Float, Float) -> Unit,
    onToggleLayoutDirection: () -> Unit,
    onRunAutoLayout: () -> Unit,
    onConvertNodeToTask: (
        boardId: String,
        nodeId: String,
        title: String,
        dueDateEpochDay: Long?,
        dueTimeMinutes: Int?,
        priority: TaskPriority
    ) -> Unit,
    onExportAsNote: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(uiState.mindMapBoards.isEmpty()) {
        if (uiState.mindMapBoards.isEmpty()) {
            onEnsureInitialBoard()
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extendedColors = FolioThemeExtras.colors
    val strings = FolioStrings.current

    val activeBoard = uiState.activeMindMapBoard
    LaunchedEffect(activeBoard?.id) {
        val board = activeBoard ?: return@LaunchedEffect
        val validSelection = uiState.selectedMindMapNodeId?.let { id -> board.nodes.any { it.id == id } } == true
        if (!validSelection) {
            val rootId = board.nodes.firstOrNull { it.parentId == null }?.id ?: board.nodes.firstOrNull()?.id
            if (rootId != null) {
                onSelectNode(rootId)
            }
        }
    }
    val tasksById = remember(uiState.allTasks) {
        uiState.allTasks.associateBy { it.id }
    }

    var showBoardsDialog by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var nodeForTaskConversion by remember { mutableStateOf<MindMapNode?>(null) }
    var nodeForAttachments by remember { mutableStateOf<MindMapNode?>(null) }

    // Zero-permission SAF launchers for exporting high-res PNG and vector SVG files
    val exportPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val board = activeBoard ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = MindMapExporter.renderToPngBytes(board, extendedColors, isDarkTheme)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        }
                        true
                    }.getOrDefault(false)
                }
                onShowMessage(
                    if (success) "Exported \"${board.title}\" as PNG" else "Could not save PNG image"
                )
            }
        }
    }

    val exportSvgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/svg+xml")
    ) { uri ->
        val board = activeBoard ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        val svg = MindMapExporter.renderToSvg(board, extendedColors, isDarkTheme)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(svg.toByteArray(Charsets.UTF_8))
                        }
                        true
                    }.getOrDefault(false)
                }
                onShowMessage(
                    if (success) "Exported \"${board.title}\" as SVG" else "Could not save SVG file"
                )
            }
        }
    }

    fun safeFilename(raw: String, ext: String): String {
        val base = raw.trim().replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').ifBlank { "mindmap" }
        return "$base.$ext"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("brainstorming_screen")
    ) {
        // Top Board Management & Export Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Board Switcher Button
                    Surface(
                        onClick = { showBoardsDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mindmap_board_switcher_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Hub,
                                contentDescription = "Switch mind map board",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = activeBoard?.title ?: "Mind Map Studio",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.mindMapBoards.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${uiState.mindMapBoards.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Quick Create Board Button
                    IconButton(
                        onClick = {
                            onCreateBoard("Mind Map ${uiState.mindMapBoards.size + 1}")
                        },
                        modifier = Modifier.testTag("mindmap_quick_new_board_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create new mind map board",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Unified Export Menu (PNG, SVG, and Export as Note)
                    Box {
                        FilledTonalButton(
                            onClick = { showExportMenu = true },
                            enabled = activeBoard != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("mindmap_export_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.IosShare,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export", maxLines = 1)
                        }

                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Export as PNG Image") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Image, contentDescription = null)
                                },
                                onClick = {
                                    showExportMenu = false
                                    activeBoard?.let { b ->
                                        exportPngLauncher.launch(safeFilename(b.title, "png"))
                                    }
                                },
                                modifier = Modifier.testTag("mindmap_export_png_item")
                            )
                            DropdownMenuItem(
                                text = { Text("Export as SVG Vector") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Code, contentDescription = null)
                                },
                                onClick = {
                                    showExportMenu = false
                                    activeBoard?.let { b ->
                                        exportSvgLauncher.launch(safeFilename(b.title, "svg"))
                                    }
                                },
                                modifier = Modifier.testTag("mindmap_export_svg_item")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(strings.exportAsNote) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Description, contentDescription = null)
                                },
                                onClick = {
                                    showExportMenu = false
                                    onExportAsNote()
                                },
                                modifier = Modifier.testTag("mindmap_export_note_item")
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Main Infinite Mind Map Canvas (explicit LTR coordinate space so pan/zoom/offset align with Bezier Canvas in Arabic RTL)
        Box(modifier = Modifier.weight(1f)) {
            if (activeBoard != null) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    MindMapCanvas(
                        board = activeBoard,
                        tasksById = tasksById,
                        selectedNodeId = uiState.selectedMindMapNodeId,
                        editingNodeId = uiState.editingMindMapNodeId,
                        onSelectNode = onSelectNode,
                        onStartInlineEdit = onStartInlineEdit,
                        onCommitInlineEdit = onCommitInlineEdit,
                        onAddChild = onAddChild,
                        onAddSibling = onAddSibling,
                        onChangeBranchColor = onChangeBranchColor,
                        onChangeNodeStatus = onChangeNodeStatus,
                        onOpenAttachments = { node -> nodeForAttachments = node },
                        onToggleCollapse = onToggleCollapse,
                        onDeleteNode = onDeleteNode,
                        onMoveNode = onMoveNode,
                        onToggleLayoutDirection = onToggleLayoutDirection,
                        onRunAutoLayout = onRunAutoLayout,
                        onOpenConvertToTask = { node -> nodeForTaskConversion = node },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (activeBoard.nodes.size == 1 && uiState.selectedMindMapNodeId == null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Tap node for controls · Double-tap to edit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBoardsDialog) {
        BoardsManagerDialog(
            boards = uiState.mindMapBoards,
            activeBoardId = activeBoard?.id,
            onSelectBoard = onSelectBoard,
            onCreateBoard = onCreateBoard,
            onRenameBoard = onRenameBoard,
            onDuplicateBoard = onDuplicateBoard,
            onDeleteBoard = onDeleteBoard,
            onDismiss = { showBoardsDialog = false }
        )
    }

    nodeForAttachments?.let { node ->
        NodeAttachmentsDialog(
            node = node,
            onSave = { status, linkUrl, imageSource ->
                onSaveNodeAttachments(node.id, status, linkUrl, imageSource)
                nodeForAttachments = null
            },
            onDismiss = { nodeForAttachments = null }
        )
    }

    nodeForTaskConversion?.let { node ->
        if (activeBoard != null) {
            ConvertMindMapNodeToTaskDialog(
                node = node,
                existingTask = node.linkedTaskId?.let { tasksById[it] },
                onConfirm = { title, dueDate, dueTime, priority ->
                    onConvertNodeToTask(activeBoard.id, node.id, title, dueDate, dueTime, priority)
                    nodeForTaskConversion = null
                },
                onDismiss = { nodeForTaskConversion = null }
            )
        }
    }
}
