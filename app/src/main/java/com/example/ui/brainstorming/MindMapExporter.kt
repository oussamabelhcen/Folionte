package com.example.ui.brainstorming

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.example.data.model.MindMapBoard
import com.example.data.model.MindMapLayoutDirection
import com.example.data.model.MindMapNode
import com.example.data.model.NodeStatus
import com.example.ui.theme.FolioExtendedColors
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.PaperBackground
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

object MindMapExporter {

    private const val WORLD_PADDING = 72f
    private const val MAX_BITMAP_DIM_PX = 4096

    /**
     * Validates and normalizes user-entered reference URLs.
     * Allows only http/https URLs with a non-empty host.
     */
    fun sanitizeExternalUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (parsed.host.isNullOrBlank()) return null
        return withScheme
    }

    /**
     * Compresses a user-selected Photo Picker URI into a compact Base64 JPEG data URL
     * suitable for fast local Room persistence.
     */
    fun compressUriToBase64DataUrl(context: Context, uri: Uri, maxEdgePx: Int = 480): String? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
            while (longest / sampleSize > maxEdgePx * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val scaleRatio = minOf(
                1f,
                maxEdgePx.toFloat() / max(decoded.width, decoded.height).coerceAtLeast(1)
            )
            val scaled = if (scaleRatio < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scaleRatio).roundToInt().coerceAtLeast(1),
                    (decoded.height * scaleRatio).roundToInt().coerceAtLeast(1),
                    true
                ).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
            scaled.recycle()
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$encoded"
        }.getOrNull()
    }

    /**
     * Decodes a Base64 data URL into a Compose ImageBitmap safely.
     */
    fun decodeBase64ImageBitmap(source: String): ImageBitmap? {
        if (!source.startsWith("data:image/")) return null
        val commaIndex = source.indexOf(',')
        if (commaIndex == -1) return null
        return runCatching {
            val base64Part = source.substring(commaIndex + 1)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    /**
     * Renders the full Mind Map board as a crisp high-resolution PNG byte array.
     */
    fun renderToPngBytes(
        board: MindMapBoard,
        extendedColors: FolioExtendedColors,
        isDarkTheme: Boolean
    ): ByteArray {
        val visible = MindMapLayoutEngine.visibleNodes(board.nodes)
        val bounds = MindMapLayoutEngine.computeBounds(visible)
        val worldW = bounds.width + WORLD_PADDING * 2f
        val worldH = bounds.height + WORLD_PADDING * 2f

        val baseScale = 3f
        val clampedScale = minOf(
            baseScale,
            MAX_BITMAP_DIM_PX / worldW.coerceAtLeast(1f),
            MAX_BITMAP_DIM_PX / worldH.coerceAtLeast(1f)
        ).coerceAtLeast(1f)

        val bmpW = ceil(worldW * clampedScale).toInt().coerceAtLeast(300)
        val bmpH = ceil(worldH * clampedScale).toInt().coerceAtLeast(220)
        val offsetX = -bounds.minX + WORLD_PADDING
        val offsetY = -bounds.minY + WORLD_PADDING

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background
        val bgColor = if (isDarkTheme) ObsidianBackground else PaperBackground
        canvas.drawColor(bgColor.toArgb())

        // Subtle dot-grid
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = extendedColors.dotGridColor.toArgb()
            style = Paint.Style.FILL
        }
        val dotSpacing = 28f * clampedScale
        val dotRadius = 1.4f * clampedScale
        var gx = dotSpacing / 2f
        while (gx < bmpW) {
            var gy = dotSpacing / 2f
            while (gy < bmpH) {
                canvas.drawCircle(gx, gy, dotRadius, dotPaint)
                gy += dotSpacing
            }
            gx += dotSpacing
        }

        val visibleById = visible.associateBy { it.id }

        // Bezier connectors
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * clampedScale
            strokeCap = Paint.Cap.ROUND
        }

        visible.forEach { child ->
            val parentId = child.parentId ?: return@forEach
            val parent = visibleById[parentId] ?: return@forEach
            val curve = computeBezierPoints(parent, child, board.layoutDirection, offsetX, offsetY, clampedScale)
            linePaint.color = extendedColors.branchPalette(child.color).accent.toArgb()
            val path = Path().apply {
                moveTo(curve.x1, curve.y1)
                cubicTo(curve.cx1, curve.cy1, curve.cx2, curve.cy2, curve.x2, curve.y2)
            }
            canvas.drawPath(path, linePaint)
        }

        // Nodes
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * clampedScale
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        visible.forEach { node ->
            val isRoot = node.parentId == null
            val palette = extendedColors.branchPalette(node.color)
            val w = MindMapLayoutEngine.nodeWidthDp(node) * clampedScale
            val h = MindMapLayoutEngine.nodeHeightDp(node) * clampedScale
            val cx = (node.x + offsetX) * clampedScale
            val cy = (node.y + offsetY) * clampedScale
            val rect = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
            val radius = (if (isRoot) 18f else 14f) * clampedScale

            fillPaint.color = if (isRoot) palette.accent.toArgb() else palette.surface.toArgb()
            canvas.drawRoundRect(rect, radius, radius, fillPaint)

            strokePaint.color = if (isRoot) palette.accent.toArgb() else palette.border.toArgb()
            canvas.drawRoundRect(rect, radius, radius, strokePaint)

            if (!isRoot) {
                fillPaint.color = palette.accent.toArgb()
                val stripeRect = RectF(rect.left, rect.top, rect.left + 6f * clampedScale, rect.bottom)
                canvas.save()
                val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                canvas.clipPath(clipPath)
                canvas.drawRect(stripeRect, fillPaint)
                canvas.restore()
            }

            // Label (with optional status emoji & link indicator)
            textPaint.textSize = (if (isRoot) 15f else 13f) * clampedScale
            textPaint.typeface = Typeface.create(
                Typeface.SANS_SERIF,
                if (isRoot) Typeface.BOLD else Typeface.NORMAL
            )
            textPaint.color = if (isRoot) {
                if (isDarkTheme) ObsidianBackground.toArgb() else Color.White.toArgb()
            } else {
                palette.onSurface.toArgb()
            }

            val displayLabel = buildNodeDisplayLabel(node)
            val maxTextW = w - (if (isRoot) 24f else 28f) * clampedScale
            val trimmedLabel = ellipsizeForPaint(displayLabel, textPaint, maxTextW)
            val fm = textPaint.fontMetrics
            val textY = cy - (fm.ascent + fm.descent) / 2f
            val textX = rect.left + (if (isRoot) 14f else 16f) * clampedScale
            canvas.drawText(trimmedLabel, textX, textY, textPaint)
        }

        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    /**
     * Renders the full Mind Map board as a clean, standards-compliant SVG string.
     */
    fun renderToSvg(
        board: MindMapBoard,
        extendedColors: FolioExtendedColors,
        isDarkTheme: Boolean
    ): String {
        val visible = MindMapLayoutEngine.visibleNodes(board.nodes)
        val bounds = MindMapLayoutEngine.computeBounds(visible)
        val worldW = (bounds.width + WORLD_PADDING * 2f).roundToInt().coerceAtLeast(320)
        val worldH = (bounds.height + WORLD_PADDING * 2f).roundToInt().coerceAtLeast(240)
        val offsetX = -bounds.minX + WORLD_PADDING
        val offsetY = -bounds.minY + WORLD_PADDING

        val bgHex = colorToHex(if (isDarkTheme) ObsidianBackground else PaperBackground)
        val dotHex = colorToHex(extendedColors.dotGridColor)
        val rootTextHex = if (isDarkTheme) colorToHex(ObsidianBackground) else "#FFFFFF"

        val visibleById = visible.associateBy { it.id }

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine(
                """<svg xmlns="http://www.w3.org/2000/svg" width="$worldW" height="$worldH" viewBox="0 0 $worldW $worldH">"""
            )
            appendLine("""  <defs>""")
            appendLine("""    <pattern id="folioDots" width="28" height="28" patternUnits="userSpaceOnUse">""")
            appendLine("""      <circle cx="14" cy="14" r="1.4" fill="$dotHex" />""")
            appendLine("""    </pattern>""")
            appendLine("""  </defs>""")
            appendLine("""  <rect width="100%" height="100%" fill="$bgHex" />""")
            appendLine("""  <rect width="100%" height="100%" fill="url(#folioDots)" />""")

            // Curves layer
            appendLine("""  <g id="connectors" fill="none" stroke-width="2.5" stroke-linecap="round">""")
            visible.forEach { child ->
                val parentId = child.parentId ?: return@forEach
                val parent = visibleById[parentId] ?: return@forEach
                val c = computeBezierPoints(parent, child, board.layoutDirection, offsetX, offsetY, 1f)
                val accentHex = colorToHex(extendedColors.branchPalette(child.color).accent)
                appendLine(
                    """    <path d="M ${fmt(c.x1)} ${fmt(c.y1)} C ${fmt(c.cx1)} ${fmt(c.cy1)}, ${fmt(c.cx2)} ${fmt(c.cy2)}, ${fmt(c.x2)} ${fmt(c.y2)}" stroke="$accentHex" />"""
                )
            }
            appendLine("""  </g>""")

            // Nodes layer
            appendLine("""  <g id="nodes" font-family="-apple-system, BlinkMacSystemFont, 'Inter', 'Segoe UI', sans-serif">""")
            visible.forEach { node ->
                val isRoot = node.parentId == null
                val palette = extendedColors.branchPalette(node.color)
                val w = MindMapLayoutEngine.nodeWidthDp(node)
                val h = MindMapLayoutEngine.nodeHeightDp(node)
                val x = node.x + offsetX - w / 2f
                val y = node.y + offsetY - h / 2f
                val rx = if (isRoot) 18 else 14
                val fillHex = colorToHex(if (isRoot) palette.accent else palette.surface)
                val strokeHex = colorToHex(if (isRoot) palette.accent else palette.border)
                val accentHex = colorToHex(palette.accent)
                val textHex = if (isRoot) rootTextHex else colorToHex(palette.onSurface)
                val fontSize = if (isRoot) 15 else 13
                val fontWeight = if (isRoot) 700 else 600

                val label = xmlEscape(buildNodeDisplayLabel(node).take(32))
                appendLine("""    <g>""")
                appendLine(
                    """      <rect x="${fmt(x)}" y="${fmt(y)}" width="${fmt(w)}" height="${fmt(h)}" rx="$rx" fill="$fillHex" stroke="$strokeHex" stroke-width="1.5" />"""
                )
                if (!isRoot) {
                    appendLine(
                        """      <rect x="${fmt(x)}" y="${fmt(y + 6f)}" width="5" height="${fmt(h - 12f)}" rx="2.5" fill="$accentHex" />"""
                    )
                }
                appendLine(
                    """      <text x="${fmt(x + 15f)}" y="${fmt(y + h / 2f + 4.5f)}" fill="$textHex" font-size="$fontSize" font-weight="$fontWeight">$label</text>"""
                )
                appendLine("""    </g>""")
            }
            appendLine("""  </g>""")
            appendLine("""</svg>""")
        }
    }

    private data class BezierCurve(
        val x1: Float,
        val y1: Float,
        val cx1: Float,
        val cy1: Float,
        val cx2: Float,
        val cy2: Float,
        val x2: Float,
        val y2: Float
    )

    private fun computeBezierPoints(
        parent: MindMapNode,
        child: MindMapNode,
        direction: MindMapLayoutDirection,
        offsetX: Float,
        offsetY: Float,
        scale: Float
    ): BezierCurve {
        val px = (parent.x + offsetX) * scale
        val py = (parent.y + offsetY) * scale
        val cx = (child.x + offsetX) * scale
        val cy = (child.y + offsetY) * scale

        val phw = (MindMapLayoutEngine.nodeWidthDp(parent) * scale) / 2f
        val phh = (MindMapLayoutEngine.nodeHeightDp(parent) * scale) / 2f
        val chw = (MindMapLayoutEngine.nodeWidthDp(child) * scale) / 2f
        val chh = (MindMapLayoutEngine.nodeHeightDp(child) * scale) / 2f

        return when (direction) {
            MindMapLayoutDirection.LEFT_TO_RIGHT -> {
                val isRight = cx >= px
                val x1 = if (isRight) px + phw else px - phw
                val y1 = py
                val x2 = if (isRight) cx - chw else cx + chw
                val y2 = cy
                val ctrl = max(abs(x2 - x1) * 0.52f, 44f * scale)
                BezierCurve(
                    x1 = x1,
                    y1 = y1,
                    cx1 = if (isRight) x1 + ctrl else x1 - ctrl,
                    cy1 = y1,
                    cx2 = if (isRight) x2 - ctrl else x2 + ctrl,
                    cy2 = y2,
                    x2 = x2,
                    y2 = y2
                )
            }

            MindMapLayoutDirection.TOP_TO_BOTTOM -> {
                val isBelow = cy >= py
                val x1 = px
                val y1 = if (isBelow) py + phh else py - phh
                val x2 = cx
                val y2 = if (isBelow) cy - chh else cy + chh
                val ctrl = max(abs(y2 - y1) * 0.52f, 38f * scale)
                BezierCurve(
                    x1 = x1,
                    y1 = y1,
                    cx1 = x1,
                    cy1 = if (isBelow) y1 + ctrl else y1 - ctrl,
                    cx2 = x2,
                    cy2 = if (isBelow) y2 - ctrl else y2 + ctrl,
                    x2 = x2,
                    y2 = y2
                )
            }
        }
    }

    private fun buildNodeDisplayLabel(node: MindMapNode): String {
        val parts = mutableListOf<String>()
        if (node.status != NodeStatus.NONE && node.status.emoji.isNotEmpty()) {
            parts.add(node.status.emoji)
        }
        parts.add(node.text)
        return parts.joinToString(" ")
    }

    private fun ellipsizeForPaint(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun colorToHex(color: Color): String {
        val argb = color.toArgb() and 0xFFFFFF
        return String.format("#%06X", argb)
    }

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.1f", v)

    private fun xmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
