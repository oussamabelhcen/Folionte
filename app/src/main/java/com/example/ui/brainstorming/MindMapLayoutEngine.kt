package com.example.ui.brainstorming

import com.example.data.model.MindMapLayoutDirection
import com.example.data.model.MindMapNode

object MindMapLayoutEngine {
    const val ROOT_WIDTH_DP = 196f
    const val ROOT_HEIGHT_DP = 70f
    const val NODE_WIDTH_DP = 180f
    const val NODE_HEIGHT_DP = 62f

    private const val LTR_HORIZONTAL_STEP = 244f
    private const val LTR_VERTICAL_GAP = 24f

    private const val TTB_VERTICAL_STEP = 136f
    private const val TTB_HORIZONTAL_GAP = 26f

    fun nodeWidthDp(node: MindMapNode): Float =
        if (node.parentId == null) ROOT_WIDTH_DP else NODE_WIDTH_DP

    fun nodeHeightDp(node: MindMapNode): Float =
        if (node.parentId == null) ROOT_HEIGHT_DP else NODE_HEIGHT_DP

    /**
     * Returns only nodes reachable from the root without crossing any collapsed ancestor.
     */
    fun visibleNodes(allNodes: List<MindMapNode>): List<MindMapNode> {
        if (allNodes.isEmpty()) return emptyList()
        val root = allNodes.firstOrNull { it.parentId == null } ?: allNodes.first()
        val childrenMap = allNodes.groupBy { it.parentId }
        val result = mutableListOf<MindMapNode>()
        val visited = mutableSetOf<String>()

        fun dfs(node: MindMapNode) {
            if (!visited.add(node.id)) return
            result.add(node)
            if (!node.isCollapsed) {
                childrenMap[node.id]
                    .orEmpty()
                    .sortedBy { it.orderIndex }
                    .forEach { dfs(it) }
            }
        }
        dfs(root)
        return result
    }

    /**
     * Counts all descendants (direct and indirect) under a node.
     */
    fun countDescendants(nodeId: String, allNodes: List<MindMapNode>): Int {
        val childrenMap = allNodes.groupBy { it.parentId }
        fun count(id: String): Int {
            val kids = childrenMap[id].orEmpty()
            return kids.size + kids.sumOf { count(it.id) }
        }
        return count(nodeId)
    }

    /**
     * Collects a node's ID plus all descendant IDs (used for branch deletion or color cascades).
     */
    fun collectSubtreeIds(nodeId: String, allNodes: List<MindMapNode>): Set<String> {
        val childrenMap = allNodes.groupBy { it.parentId }
        val ids = mutableSetOf<String>()
        fun walk(id: String) {
            ids.add(id)
            childrenMap[id].orEmpty().forEach { walk(it.id) }
        }
        walk(nodeId)
        return ids
    }

    /**
     * Clean XMind/MindMeister-style tree auto-layout supporting both Left-to-Right and Top-to-Bottom.
     * Hidden (collapsed) descendants are parked near their collapsed parent so expanding them is tidy.
     */
    fun applyTreeLayout(
        allNodes: List<MindMapNode>,
        direction: MindMapLayoutDirection
    ): List<MindMapNode> {
        if (allNodes.isEmpty()) return emptyList()
        val root = allNodes.firstOrNull { it.parentId == null } ?: allNodes.first()
        val childrenMap = allNodes.groupBy { it.parentId }
        val positioned = mutableMapOf<String, Pair<Float, Float>>()

        when (direction) {
            MindMapLayoutDirection.LEFT_TO_RIGHT -> {
                val subtreeHeights = mutableMapOf<String, Float>()

                fun measureHeight(node: MindMapNode): Float {
                    val ownHeight = nodeHeightDp(node)
                    if (node.isCollapsed) {
                        subtreeHeights[node.id] = ownHeight
                        return ownHeight
                    }
                    val kids = childrenMap[node.id].orEmpty().sortedBy { it.orderIndex }
                    if (kids.isEmpty()) {
                        subtreeHeights[node.id] = ownHeight
                        return ownHeight
                    }
                    val kidsTotal = kids.sumOf { measureHeight(it).toDouble() }.toFloat() +
                        LTR_VERTICAL_GAP * (kids.size - 1)
                    val total = maxOf(ownHeight, kidsTotal)
                    subtreeHeights[node.id] = total
                    return total
                }

                fun place(node: MindMapNode, x: Float, centerY: Float) {
                    positioned[node.id] = x to centerY
                    val kids = childrenMap[node.id].orEmpty().sortedBy { it.orderIndex }
                    if (kids.isEmpty() || node.isCollapsed) return
                    val kidsSpan = kids.sumOf { (subtreeHeights[it.id] ?: nodeHeightDp(it)).toDouble() }.toFloat() +
                        LTR_VERTICAL_GAP * (kids.size - 1)
                    var cursorY = centerY - kidsSpan / 2f
                    kids.forEach { child ->
                        val childSpan = subtreeHeights[child.id] ?: nodeHeightDp(child)
                        val childCenterY = cursorY + childSpan / 2f
                        place(child, x + LTR_HORIZONTAL_STEP, childCenterY)
                        cursorY += childSpan + LTR_VERTICAL_GAP
                    }
                }

                measureHeight(root)
                place(root, 0f, 0f)
            }

            MindMapLayoutDirection.TOP_TO_BOTTOM -> {
                val subtreeWidths = mutableMapOf<String, Float>()

                fun measureWidth(node: MindMapNode): Float {
                    val ownWidth = nodeWidthDp(node)
                    if (node.isCollapsed) {
                        subtreeWidths[node.id] = ownWidth
                        return ownWidth
                    }
                    val kids = childrenMap[node.id].orEmpty().sortedBy { it.orderIndex }
                    if (kids.isEmpty()) {
                        subtreeWidths[node.id] = ownWidth
                        return ownWidth
                    }
                    val kidsTotal = kids.sumOf { measureWidth(it).toDouble() }.toFloat() +
                        TTB_HORIZONTAL_GAP * (kids.size - 1)
                    val total = maxOf(ownWidth, kidsTotal)
                    subtreeWidths[node.id] = total
                    return total
                }

                fun place(node: MindMapNode, centerX: Float, y: Float) {
                    positioned[node.id] = centerX to y
                    val kids = childrenMap[node.id].orEmpty().sortedBy { it.orderIndex }
                    if (kids.isEmpty() || node.isCollapsed) return
                    val kidsSpan = kids.sumOf { (subtreeWidths[it.id] ?: nodeWidthDp(it)).toDouble() }.toFloat() +
                        TTB_HORIZONTAL_GAP * (kids.size - 1)
                    var cursorX = centerX - kidsSpan / 2f
                    kids.forEach { child ->
                        val childSpan = subtreeWidths[child.id] ?: nodeWidthDp(child)
                        val childCenterX = cursorX + childSpan / 2f
                        place(child, childCenterX, y + TTB_VERTICAL_STEP)
                        cursorX += childSpan + TTB_HORIZONTAL_GAP
                    }
                }

                measureWidth(root)
                place(root, 0f, 0f)
            }
        }

        return allNodes.map { node ->
            val pos = positioned[node.id]
            if (pos != null) {
                node.copy(x = pos.first, y = pos.second)
            } else {
                node
            }
        }
    }

    data class WorldBounds(
        val minX: Float,
        val maxX: Float,
        val minY: Float,
        val maxY: Float
    ) {
        val width: Float get() = (maxX - minX).coerceAtLeast(1f)
        val height: Float get() = (maxY - minY).coerceAtLeast(1f)
        val centerX: Float get() = (minX + maxX) / 2f
        val centerY: Float get() = (minY + maxY) / 2f
    }

    fun computeBounds(visible: List<MindMapNode>): WorldBounds {
        if (visible.isEmpty()) {
            return WorldBounds(-120f, 120f, -80f, 80f)
        }
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        visible.forEach { node ->
            val nx = if (node.x.isFinite()) node.x else 0f
            val ny = if (node.y.isFinite()) node.y else 0f
            val hw = nodeWidthDp(node) / 2f
            val hh = nodeHeightDp(node) / 2f
            minX = minOf(minX, nx - hw)
            maxX = maxOf(maxX, nx + hw)
            minY = minOf(minY, ny - hh)
            maxY = maxOf(maxY, ny + hh)
        }
        return WorldBounds(minX, maxX, minY, maxY)
    }
}
