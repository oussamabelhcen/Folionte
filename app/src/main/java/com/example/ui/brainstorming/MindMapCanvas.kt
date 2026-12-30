package com.example.ui.brainstorming

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.BranchColor
import com.example.data.model.MindMapBoard
import com.example.data.model.MindMapLayoutDirection
import com.example.data.model.MindMapNode
import com.example.data.model.NodeStatus
import com.example.data.model.TaskRecord
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun MindMapCanvas(
    board: MindMapBoard,
    tasksById: Map<String, TaskRecord>,
    selectedNodeId: String?,
    editingNodeId: String?,
    onSelectNode: (String?) -> Unit,
    onStartInlineEdit: (String) -> Unit,
    onCommitInlineEdit: (String, String) -> Unit,
    onAddChild: (String?) -> Unit,
    onAddSibling: (String) -> Unit,
    onChangeBranchColor: (String, BranchColor) -> Unit,
    onChangeNodeStatus: (String, NodeStatus) -> Unit,
    onOpenAttachments: (MindMapNode) -> Unit,
    onToggleCollapse: (String) -> Unit,
    onDeleteNode: (String) -> Unit,
    onMoveNode: (String, Float, Float) -> Unit,
    onToggleLayoutDirection: () -> Unit,
    onRunAutoLayout: () -> Unit,
    onOpenConvertToTask: (MindMapNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val densityPx = density.density
    val extras = FolioThemeExtras.colors

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(board.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(board.id) { mutableStateOf(Offset.Zero) }
    var didInitialFit by remember(board.id) { mutableStateOf(false) }
    var previousNodeCount by remember(board.id) { mutableIntStateOf(board.nodes.size) }

    var draggingNodeId by remember { mutableStateOf<String?>(null) }
    var dragDeltaDp by remember { mutableStateOf(Offset.Zero) }
    var activePopover by remember(selectedNodeId) { mutableStateOf<String?>(null) } // "color" | "status"

    val canvasFocusRequester = remember { FocusRequester() }

    val visibleNodes = remember(board.nodes) {
        MindMapLayoutEngine.visibleNodes(board.nodes)
    }
    val nodesById = remember(board.nodes) {
        board.nodes.associateBy { it.id }
    }
    val rootNode = remember(board.nodes) {
        board.nodes.firstOrNull { it.parentId == null } ?: board.nodes.firstOrNull()
    }
    val childCountByParent = remember(board.nodes) {
        board.nodes.groupBy { it.parentId }.mapValues { it.value.size }
    }
    val selectedNode = selectedNodeId?.let { nodesById[it] }
    val guaranteedParentId = selectedNode?.id ?: rootNode?.id

    val fitToView: () -> Unit = {
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            val bounds = MindMapLayoutEngine.computeBounds(visibleNodes)
            val padPx = 84f * densityPx
            val availW = (viewportSize.width - padPx * 2f).coerceAtLeast(120f)
            val availH = (viewportSize.height - padPx * 2f).coerceAtLeast(120f)
            val worldW = (bounds.width * densityPx).coerceAtLeast(1f)
            val worldH = (bounds.height * densityPx).coerceAtLeast(1f)
            val targetZoom = minOf(availW / worldW, availH / worldH).coerceIn(0.45f, 1.05f)
            zoom = targetZoom
            panOffset = Offset(
                x = -bounds.centerX * densityPx * targetZoom,
                y = -bounds.centerY * densityPx * targetZoom
            )
        }
    }

    LaunchedEffect(board.id, viewportSize) {
        if (!didInitialFit && viewportSize.width > 0 && viewportSize.height > 0) {
            fitToView()
            didInitialFit = true
        }
    }

    fun effectiveNodePos(node: MindMapNode): Offset {
        val baseX = if (node.x.isFinite()) node.x else 0f
        val baseY = if (node.y.isFinite()) node.y else 0f
        return if (node.id == draggingNodeId) {
            Offset(baseX + dragDeltaDp.x, baseY + dragDeltaDp.y)
        } else {
            Offset(baseX, baseY)
        }
    }

    fun worldToScreen(worldDp: Offset, activeZoom: Float = zoom, activePan: Offset = panOffset): Offset {
        val cx = viewportSize.width / 2f
        val cy = viewportSize.height / 2f
        return Offset(
            x = cx + activePan.x + worldDp.x * densityPx * activeZoom,
            y = cy + activePan.y + worldDp.y * densityPx * activeZoom
        )
    }

    // Automatically pan (and gently zoom if needed) whenever a child/sibling node is added so it is always clearly visible
    LaunchedEffect(board.id, board.nodes.size, selectedNodeId, viewportSize) {
        val grew = board.nodes.size > previousNodeCount
        previousNodeCount = board.nodes.size
        if (!grew || viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect

        val target = selectedNodeId?.let { nodesById[it] } ?: return@LaunchedEffect
        val targetWorld = effectiveNodePos(target)
        val halfW = (MindMapLayoutEngine.nodeWidthDp(target) * densityPx * zoom) / 2f
        val halfH = (MindMapLayoutEngine.nodeHeightDp(target) * densityPx * zoom) / 2f

        val marginLeft = 24f * densityPx
        val marginRight = 64f * densityPx // leave room for edge "+" button
        val marginTop = 64f * densityPx
        val marginBottom = 136f * densityPx // leave room for bottom actions toolbar

        val parent = target.parentId?.let { nodesById[it] }
        if (parent != null && board.nodes.size <= 3) {
            // For the very first 1-2 children, frame both parent and new child nicely on screen
            val bounds = MindMapLayoutEngine.computeBounds(visibleNodes)
            val padX = 56f * densityPx
            val padY = 96f * densityPx
            val availW = (viewportSize.width - padX * 2f).coerceAtLeast(120f)
            val availH = (viewportSize.height - padY * 2f).coerceAtLeast(120f)
            val worldW = (bounds.width * densityPx).coerceAtLeast(1f)
            val worldH = (bounds.height * densityPx).coerceAtLeast(1f)
            val fittedZoom = minOf(availW / worldW, availH / worldH).coerceIn(0.62f, 1.0f)
            zoom = fittedZoom
            panOffset = Offset(
                x = -bounds.centerX * densityPx * fittedZoom,
                y = -bounds.centerY * densityPx * fittedZoom - 18f * densityPx
            )
            return@LaunchedEffect
        }

        val screenPos = worldToScreen(targetWorld)
        var dx = 0f
        var dy = 0f

        if (screenPos.x + halfW + marginRight > viewportSize.width) {
            dx = (viewportSize.width - marginRight - halfW) - screenPos.x
        } else if (screenPos.x - halfW < marginLeft) {
            dx = (marginLeft + halfW) - screenPos.x
        }

        if (screenPos.y + halfH + marginBottom > viewportSize.height) {
            dy = (viewportSize.height - marginBottom - halfH) - screenPos.y
        } else if (screenPos.y - halfH < marginTop) {
            dy = (marginTop + halfH) - screenPos.y
        }

        if (dx != 0f || dy != 0f) {
            panOffset = Offset(panOffset.x + dx, panOffset.y + dy)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background)
            .focusRequester(canvasFocusRequester)
            .focusable()
            .onSizeChanged { viewportSize = it }
            .onPreviewKeyEvent { keyEvent ->
                if (editingNodeId == null && keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.key) {
                        Key.Tab -> {
                            onAddChild(guaranteedParentId)
                            true
                        }
                        Key.Enter -> {
                            if (selectedNode != null && selectedNode.parentId != null) {
                                onAddSibling(selectedNode.id)
                            } else {
                                onAddChild(guaranteedParentId)
                            }
                            true
                        }
                        Key.Delete, Key.Backspace -> {
                            if (selectedNode != null && selectedNode.parentId != null) {
                                onDeleteNode(selectedNode.id)
                                true
                            } else false
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .testTag("mind_map_canvas")
    ) {
        // Layer 1: Dedicated Background Gesture Surface + Adaptive Dot-Grid + Dynamic Bezier Connectors
        // Isolated as a sibling behind nodes and toolbars so button/node taps never trigger background deselect or pan.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) {
                                val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (scrollY != 0f) {
                                    val factor = if (scrollY < 0f) 1.12f else 0.89f
                                    zoom = (zoom * factor).coerceIn(0.35f, 2.4f)
                                }
                            }
                        }
                    }
                }
                .pointerInput(board.id) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val oldZoom = zoom
                        val newZoom = (oldZoom * gestureZoom).coerceIn(0.35f, 2.4f)
                        val zoomRatio = newZoom / oldZoom
                        val cx = viewportSize.width / 2f
                        val cy = viewportSize.height / 2f
                        val focalFromCenter = Offset(centroid.x - cx, centroid.y - cy)
                        panOffset = Offset(
                            x = (panOffset.x - focalFromCenter.x) * zoomRatio + focalFromCenter.x + pan.x,
                            y = (panOffset.y - focalFromCenter.y) * zoomRatio + focalFromCenter.y + pan.y
                        )
                        zoom = newZoom
                    }
                }
                .pointerInput(board.id, editingNodeId) {
                    detectTapGestures {
                        onSelectNode(null)
                        activePopover = null
                        runCatching { canvasFocusRequester.requestFocus() }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
            val baseSpacingPx = 28f * densityPx
            val spacingPx = (baseSpacingPx * zoom).coerceIn(14f, 72f)
            val originX = size.width / 2f + panOffset.x
            val originY = size.height / 2f + panOffset.y
            val startX = originX - floor(originX / spacingPx) * spacingPx
            val startY = originY - floor(originY / spacingPx) * spacingPx
            val dotRadius = (1.5f * densityPx * zoom.coerceIn(0.6f, 1.4f)).coerceIn(1.2f, 3.2f)

            var gx = startX
            while (gx < size.width) {
                var gy = startY
                while (gy < size.height) {
                    drawCircle(
                        color = extras.dotGridColor,
                        radius = dotRadius,
                        center = Offset(gx, gy)
                    )
                    gy += spacingPx
                }
                gx += spacingPx
            }

            val visibleById = visibleNodes.associateBy { it.id }
            visibleNodes.forEach { child ->
                val parentId = child.parentId ?: return@forEach
                val parent = visibleById[parentId] ?: return@forEach

                val parentWorld = effectiveNodePos(parent)
                val childWorld = effectiveNodePos(child)
                val parentScreen = worldToScreen(parentWorld)
                val childScreen = worldToScreen(childWorld)

                val parentHalfW = (MindMapLayoutEngine.nodeWidthDp(parent) * densityPx * zoom) / 2f
                val parentHalfH = (MindMapLayoutEngine.nodeHeightDp(parent) * densityPx * zoom) / 2f
                val childHalfW = (MindMapLayoutEngine.nodeWidthDp(child) * densityPx * zoom) / 2f
                val childHalfH = (MindMapLayoutEngine.nodeHeightDp(child) * densityPx * zoom) / 2f

                val path = Path()
                when (board.layoutDirection) {
                    MindMapLayoutDirection.LEFT_TO_RIGHT -> {
                        val isChildRight = childScreen.x >= parentScreen.x
                        val start = Offset(
                            x = if (isChildRight) parentScreen.x + parentHalfW else parentScreen.x - parentHalfW,
                            y = parentScreen.y
                        )
                        val end = Offset(
                            x = if (isChildRight) childScreen.x - childHalfW else childScreen.x + childHalfW,
                            y = childScreen.y
                        )
                        val dx = abs(end.x - start.x)
                        val ctrlOffset = maxOf(dx * 0.52f, 44f * densityPx * zoom)
                        val c1 = Offset(if (isChildRight) start.x + ctrlOffset else start.x - ctrlOffset, start.y)
                        val c2 = Offset(if (isChildRight) end.x - ctrlOffset else end.x + ctrlOffset, end.y)
                        path.moveTo(start.x, start.y)
                        path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                    }

                    MindMapLayoutDirection.TOP_TO_BOTTOM -> {
                        val isChildBelow = childScreen.y >= parentScreen.y
                        val start = Offset(
                            x = parentScreen.x,
                            y = if (isChildBelow) parentScreen.y + parentHalfH else parentScreen.y - parentHalfH
                        )
                        val end = Offset(
                            x = childScreen.x,
                            y = if (isChildBelow) childScreen.y - childHalfH else childScreen.y + childHalfH
                        )
                        val dy = abs(end.y - start.y)
                        val ctrlOffset = maxOf(dy * 0.52f, 38f * densityPx * zoom)
                        val c1 = Offset(start.x, if (isChildBelow) start.y + ctrlOffset else start.y - ctrlOffset)
                        val c2 = Offset(end.x, if (isChildBelow) end.y - ctrlOffset else end.y + ctrlOffset)
                        path.moveTo(start.x, start.y)
                        path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                    }
                }

                val branchAccent = extras.branchPalette(child.color).accent
                val isHighlighted = child.id == selectedNodeId || parent.id == selectedNodeId
                drawPath(
                    path = path,
                    color = branchAccent.copy(alpha = if (isHighlighted) 0.95f else 0.65f),
                    style = Stroke(
                        width = (if (isHighlighted) 3.0f else 2.2f) * densityPx * zoom.coerceIn(0.6f, 1.5f),
                        cap = StrokeCap.Round
                    )
                )
            }
            }
        }

        // Layer 2: Interactive Draggable & Editable Nodes with Rich Indicators
        visibleNodes.forEach { node ->
            key(node.id) {
                val worldPos = effectiveNodePos(node)
                val screenPos = worldToScreen(worldPos)
                val widthDp = MindMapLayoutEngine.nodeWidthDp(node)
                val heightDp = MindMapLayoutEngine.nodeHeightDp(node)
                val widthPx = widthDp * densityPx
                val heightPx = heightDp * densityPx

                val directChildrenCount = childCountByParent[node.id] ?: 0
                val hiddenDescendants = if (node.isCollapsed && directChildrenCount > 0) {
                    MindMapLayoutEngine.countDescendants(node.id, board.nodes)
                } else {
                    0
                }

                MindMapNodeBox(
                    node = node,
                    linkedTask = node.linkedTaskId?.let { tasksById[it] },
                    isSelected = node.id == selectedNodeId,
                    isEditing = node.id == editingNodeId,
                    hasChildren = directChildrenCount > 0,
                    hiddenCount = hiddenDescendants,
                    zoom = zoom,
                    onTap = {
                        onSelectNode(node.id)
                        runCatching { canvasFocusRequester.requestFocus() }
                    },
                    onDoubleTap = {
                        onSelectNode(node.id)
                        onStartInlineEdit(node.id)
                    },
                    onCommitText = { newText ->
                        onCommitInlineEdit(node.id, newText)
                    },
                    onDragStart = {
                        onSelectNode(node.id)
                        draggingNodeId = node.id
                        dragDeltaDp = Offset.Zero
                    },
                    onDragDelta = { screenDrag ->
                        dragDeltaDp = Offset(
                            x = dragDeltaDp.x + screenDrag.x / (densityPx * zoom),
                            y = dragDeltaDp.y + screenDrag.y / (densityPx * zoom)
                        )
                    },
                    onDragEnd = {
                        val baseX = if (node.x.isFinite()) node.x else 0f
                        val baseY = if (node.y.isFinite()) node.y else 0f
                        val finalX = baseX + dragDeltaDp.x
                        val finalY = baseY + dragDeltaDp.y
                        draggingNodeId = null
                        dragDeltaDp = Offset.Zero
                        onMoveNode(node.id, finalX, finalY)
                    },
                    onToggleCollapse = { onToggleCollapse(node.id) },
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (screenPos.x - widthPx / 2f).roundToInt(),
                                y = (screenPos.y - heightPx / 2f).roundToInt()
                            )
                        }
                        .size(width = widthDp.dp, height = heightDp.dp)
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            transformOrigin = TransformOrigin.Center
                        }
                )
            }
        }

        // Layer 2B: Direct Edge "+" Button anchored to the selected node (effortless one-tap child creation)
        val edgeTargetNode = selectedNode ?: rootNode
        if (edgeTargetNode != null && editingNodeId != edgeTargetNode.id && viewportSize.width > 0) {
            val edgeWorld = effectiveNodePos(edgeTargetNode)
            val edgeScreen = worldToScreen(edgeWorld)
            val halfScaledW = (MindMapLayoutEngine.nodeWidthDp(edgeTargetNode) * densityPx * zoom) / 2f
            val halfScaledH = (MindMapLayoutEngine.nodeHeightDp(edgeTargetNode) * densityPx * zoom) / 2f
            val buttonOffsetPx = 18f * densityPx
            val edgeCenterX = when (board.layoutDirection) {
                MindMapLayoutDirection.LEFT_TO_RIGHT -> edgeScreen.x + halfScaledW + buttonOffsetPx
                MindMapLayoutDirection.TOP_TO_BOTTOM -> edgeScreen.x
            }
            val edgeCenterY = when (board.layoutDirection) {
                MindMapLayoutDirection.LEFT_TO_RIGHT -> edgeScreen.y
                MindMapLayoutDirection.TOP_TO_BOTTOM -> edgeScreen.y + halfScaledH + buttonOffsetPx
            }
            val touchTargetPx = 48f * densityPx
            val edgePalette = extras.branchPalette(edgeTargetNode.color)

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (edgeCenterX - touchTargetPx / 2f).roundToInt(),
                            y = (edgeCenterY - touchTargetPx / 2f).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        activePopover = null
                        onAddChild(edgeTargetNode.id)
                    }
                    .testTag("mindmap_node_edge_add_child"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = edgePalette.accent,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                    shadowElevation = 5.dp,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add child node",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Layer 3: Top-Right Layout Orientation & Auto-Layout Pill
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleLayoutDirection)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("mindmap_layout_direction_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountTree,
                        contentDescription = "Toggle tree layout direction",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (board.layoutDirection == MindMapLayoutDirection.LEFT_TO_RIGHT) "L→R" else "T→B",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )

                IconButton(
                    onClick = {
                        onRunAutoLayout()
                        fitToView()
                    },
                    modifier = Modifier.testTag("mindmap_auto_layout_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = "Auto-layout tree",
                        tint = if (board.isAutoLayout) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Layer 4: Bottom-Right Zoom & Fit-to-Screen Controls
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 88.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { zoom = (zoom / 1.2f).coerceIn(0.35f, 2.4f) },
                    modifier = Modifier.testTag("mindmap_zoom_out")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = "Zoom out",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "${(zoom * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = { zoom = (zoom * 1.2f).coerceIn(0.35f, 2.4f) },
                    modifier = Modifier.testTag("mindmap_zoom_in")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Zoom in",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                IconButton(
                    onClick = fitToView,
                    modifier = Modifier.testTag("mindmap_fit_view")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CenterFocusStrong,
                        contentDescription = "Fit to screen",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Layer 5: Floating Quick Controls Bar for Selected Node
        AnimatedVisibility(
            visible = selectedNode != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            selectedNode?.let { node ->
                val hasChildren = (childCountByParent[node.id] ?: 0) > 0
                val isRoot = node.parentId == null

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Popover A: 8-color branch picker
                    AnimatedVisibility(visible = activePopover == "color") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            tonalElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BranchColor.entries.forEach { branchColor ->
                                    val palette = extras.branchPalette(branchColor)
                                    val isCurrent = node.color == branchColor
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                            .border(
                                                width = if (isCurrent) 2.5.dp else 1.dp,
                                                color = if (isCurrent) MaterialTheme.colorScheme.onSurface else palette.border,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                onChangeBranchColor(node.id, branchColor)
                                                activePopover = null
                                            }
                                            .testTag("branch_color_${branchColor.key}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "${branchColor.label} selected",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Popover B: Quick Status Badge picker
                    AnimatedVisibility(visible = activePopover == "status") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            tonalElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NodeStatus.entries.forEach { statusOption ->
                                    val isCurrent = node.status == statusOption
                                    Surface(
                                        onClick = {
                                            onChangeNodeStatus(node.id, statusOption)
                                            activePopover = null
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        },
                                        modifier = Modifier.testTag("quick_status_${statusOption.key}")
                                    ) {
                                        Text(
                                            text = if (statusOption.emoji.isNotEmpty()) {
                                                "${statusOption.emoji} ${statusOption.label}"
                                            } else {
                                                "Clear"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isCurrent) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Floating Quick Controls Toolbar
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.testTag("mindmap_node_actions_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QuickNodeActionButton(
                                icon = Icons.Rounded.Add,
                                label = "Child",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    activePopover = null
                                    onAddChild(node.id)
                                },
                                tag = "node_action_add_child"
                            )
                            if (!isRoot) {
                                QuickNodeActionButton(
                                    icon = Icons.Outlined.SubdirectoryArrowRight,
                                    label = "Sibling",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    onClick = {
                                        activePopover = null
                                        onAddSibling(node.id)
                                    },
                                    tag = "node_action_add_sibling"
                                )
                            }
                            QuickNodeActionButton(
                                icon = Icons.Outlined.Edit,
                                label = "Edit",
                                tint = MaterialTheme.colorScheme.onSurface,
                                onClick = { onStartInlineEdit(node.id) },
                                tag = "node_action_edit"
                            )
                            QuickNodeActionButton(
                                icon = Icons.Outlined.Palette,
                                label = "Color",
                                tint = extras.branchPalette(node.color).accent,
                                onClick = {
                                    activePopover = if (activePopover == "color") null else "color"
                                },
                                tag = "node_action_color"
                            )
                            QuickNodeActionButton(
                                icon = Icons.Outlined.Flag,
                                label = "Status",
                                tint = if (node.status != NodeStatus.NONE) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = {
                                    activePopover = if (activePopover == "status") null else "status"
                                },
                                tag = "node_action_status"
                            )
                            QuickNodeActionButton(
                                icon = Icons.Outlined.AttachFile,
                                label = "Attach",
                                tint = if (node.linkUrl != null || node.imageSource != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = {
                                    activePopover = null
                                    onOpenAttachments(node)
                                },
                                tag = "node_action_attach"
                            )
                            if (hasChildren) {
                                QuickNodeActionButton(
                                    icon = if (node.isCollapsed) Icons.Outlined.UnfoldMore else Icons.Outlined.UnfoldLess,
                                    label = if (node.isCollapsed) "Expand" else "Collapse",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    onClick = { onToggleCollapse(node.id) },
                                    tag = "node_action_collapse"
                                )
                            }
                            QuickNodeActionButton(
                                icon = Icons.Outlined.TaskAlt,
                                label = if (node.linkedTaskId != null) "Task" else "To Task",
                                tint = MaterialTheme.colorScheme.tertiary,
                                onClick = { onOpenConvertToTask(node) },
                                tag = "node_action_to_task"
                            )
                            if (!isRoot) {
                                QuickNodeActionButton(
                                    icon = Icons.Outlined.DeleteOutline,
                                    label = "Delete",
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = { onDeleteNode(node.id) },
                                    tag = "node_action_delete"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Layer 5B: Fallback "+ Add Child" pill when no node is selected (always targets root node)
        AnimatedVisibility(
            visible = selectedNode == null && rootNode != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Surface(
                onClick = { onAddChild(guaranteedParentId) },
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("node_action_add_child")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add child node",
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "Add Child",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun MindMapNodeBox(
    node: MindMapNode,
    linkedTask: TaskRecord?,
    isSelected: Boolean,
    isEditing: Boolean,
    hasChildren: Boolean,
    hiddenCount: Int,
    zoom: Float,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onCommitText: (String) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onToggleCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = FolioThemeExtras.colors
    val palette = extras.branchPalette(node.color)
    val isRoot = node.parentId == null

    var editText by remember(node.id, isEditing) { mutableStateOf(node.text) }
    val editFocusRequester = remember { FocusRequester() }
    val decodedThumb = remember(node.imageSource) {
        node.imageSource?.let { MindMapExporter.decodeBase64ImageBitmap(it) }
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            runCatching { editFocusRequester.requestFocus() }
        }
    }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(if (isRoot) 18.dp else 14.dp),
            color = if (isRoot) palette.accent else palette.surface,
            border = BorderStroke(
                width = if (isSelected) 2.5.dp else 1.4.dp,
                color = when {
                    isSelected -> if (isRoot) MaterialTheme.colorScheme.onBackground else palette.accent
                    isRoot -> palette.accent
                    else -> palette.border
                }
            ),
            shadowElevation = if (isSelected) 8.dp else if (isRoot) 4.dp else 2.dp,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(node.id, isEditing) {
                    if (!isEditing) {
                        detectTapGestures(
                            onTap = { onTap() },
                            onDoubleTap = { onDoubleTap() }
                        )
                    }
                }
                .pointerInput(node.id, isEditing, zoom) {
                    if (!isEditing) {
                        detectDragGestures(
                            onDragStart = { onDragStart() },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount)
                            }
                        )
                    }
                }
                .testTag("mindmap_node_${node.id}")
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isRoot) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxSize()
                            .background(palette.accent)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp, end = if (node.imageSource != null && !isEditing) 6.dp else 10.dp, top = 5.dp, bottom = 5.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isEditing) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = editText,
                                onValueChange = { editText = it },
                                singleLine = true,
                                textStyle = (if (isRoot) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium).copy(
                                    fontWeight = if (isRoot) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isRoot) MaterialTheme.colorScheme.onPrimary else palette.onSurface
                                ),
                                cursorBrush = SolidColor(
                                    if (isRoot) MaterialTheme.colorScheme.onPrimary else palette.accent
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { onCommitText(editText) }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(editFocusRequester)
                                    .testTag("mindmap_node_inline_input")
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { onCommitText(editText) }
                                    .testTag("mindmap_node_inline_confirm"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Save node text",
                                    tint = if (isRoot) MaterialTheme.colorScheme.onPrimary else palette.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = node.text,
                            style = if (isRoot) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isRoot) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isRoot) MaterialTheme.colorScheme.onPrimary else palette.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Compact non-cluttering metadata indicators (Status, Link, Linked Task)
                    val hasIndicators = !isEditing && (
                        node.status != NodeStatus.NONE ||
                            !node.linkUrl.isNullOrBlank() ||
                            linkedTask != null
                        )
                    if (hasIndicators) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (node.status != NodeStatus.NONE) {
                                Text(
                                    text = node.status.emoji,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }

                            if (!node.linkUrl.isNullOrBlank()) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = "Has reference link",
                                    tint = if (isRoot) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                    } else {
                                        palette.accent
                                    },
                                    modifier = Modifier.size(12.dp)
                                )
                            }

                            if (linkedTask != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (linkedTask.isCompleted) {
                                            Icons.Outlined.CheckCircle
                                        } else {
                                            Icons.Outlined.TaskAlt
                                        },
                                        contentDescription = if (linkedTask.isCompleted) "Task completed" else "Linked task",
                                        tint = if (isRoot) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                        } else if (linkedTask.isCompleted) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            palette.accent
                                        },
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = when {
                                            linkedTask.isCompleted -> "Done"
                                            linkedTask.dueDateEpochDay != null -> CalendarDate.formatRelativeDate(linkedTask.dueDateEpochDay)
                                            else -> "Task"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRoot) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                        } else {
                                            palette.onSurface.copy(alpha = 0.72f)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Miniature rounded thumbnail indicator if an image is attached
                if (node.imageSource != null && !isEditing) {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                1.dp,
                                if (isRoot) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f) else palette.border,
                                RoundedCornerShape(8.dp)
                            )
                    ) {
                        if (decodedThumb != null) {
                            Image(
                                bitmap = decodedThumb,
                                contentDescription = "Attached thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            AsyncImage(
                                model = node.imageSource,
                                contentDescription = "Attached thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Collapse / Expand badge positioned at TopEnd corner so it never collides with the outgoing edge "+" button
        if (hasChildren) {
            Surface(
                onClick = onToggleCollapse,
                shape = RoundedCornerShape(999.dp),
                color = if (node.isCollapsed) palette.accent else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, palette.accent),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = (-10).dp)
                    .testTag("mindmap_collapse_badge_${node.id}")
            ) {
                Text(
                    text = if (node.isCollapsed) "+$hiddenCount" else "−",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (node.isCollapsed) MaterialTheme.colorScheme.onPrimary else palette.accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickNodeActionButton(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
