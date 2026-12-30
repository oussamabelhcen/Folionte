package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.StyleSpan
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.NoteRecord
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.stringsForLanguage
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale

/**
 * Renders a NoteRecord into a multi-page A4 PDF using Android's PdfDocument and StaticLayout
 * (API 24+), preserving full Arabic contextual glyph shaping, ligatures, BiDi reordering,
 * and RTL paragraph / checklist mirroring.
 */
object NotePdfExporter {

    private const val PAGE_WIDTH = 595   // A4 width in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842  // A4 height in PostScript points (72 dpi)
    private const val MARGIN_H = 44f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 54f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN_H * 2f).toInt()
    private const val MAX_Y = PAGE_HEIGHT - MARGIN_BOTTOM

    private const val COLOR_TEXT_PRIMARY = 0xFF0F172A.toInt()
    private const val COLOR_TEXT_SECONDARY = 0xFF475569.toInt()
    private const val COLOR_TEXT_MUTED = 0xFF64748B.toInt()
    private const val COLOR_ACCENT = 0xFF4F46E5.toInt()
    private const val COLOR_DIVIDER = 0xFFCBD5E1.toInt()
    private const val COLOR_CHECK_DONE = 0xFF16A34A.toInt()
    private const val COLOR_TAG_BG = 0xFFF1F5F9.toInt()

    fun suggestedFilename(note: NoteRecord): String {
        val raw = note.title.trim().ifBlank { "note" }
        val sanitized = raw
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .take(48)
            .ifBlank { "note" }
        return "$sanitized.pdf"
    }

    fun exportToStream(
        context: Context,
        note: NoteRecord,
        language: AppLanguage,
        outputStream: OutputStream
    ) {
        val document = buildPdfDocument(context, note, language)
        try {
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    fun exportToShareableUri(
        context: Context,
        note: NoteRecord,
        language: AppLanguage
    ): Uri {
        val exportDir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
        val filename = suggestedFilename(note)
        val outFile = File(exportDir, filename)
        val canonicalDir = exportDir.canonicalPath
        val canonicalOut = outFile.canonicalPath
        require(canonicalOut.startsWith(canonicalDir + File.separator)) {
            "Invalid export path"
        }

        FileOutputStream(outFile).use { stream ->
            exportToStream(context, note, language, stream)
        }

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    fun buildShareIntent(
        context: Context,
        pdfUri: Uri,
        note: NoteRecord,
        strings: AppStrings
    ): Intent {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, pdfUri)
            putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { strings.untitledNote })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(suggestedFilename(note), pdfUri)
        }
        return Intent.createChooser(shareIntent, strings.sharePdf)
    }

    private fun buildPdfDocument(
        context: Context,
        note: NoteRecord,
        language: AppLanguage
    ): PdfDocument {
        val strings = stringsForLanguage(language)
        val hasArabicContent = containsRtlScript(note.title) ||
            containsRtlScript(note.content) ||
            note.checklist.any { containsRtlScript(it.text) } ||
            containsRtlScript(note.folder) ||
            note.tags.any { containsRtlScript(it) }
        val isRtlDoc = language.isRtl || hasArabicContent

        val cairoFont = runCatching { ResourcesCompat.getFont(context, R.font.cairo) }.getOrNull()
        val interFont = runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull()
        val baseTypeface = if (isRtlDoc) {
            cairoFont ?: Typeface.DEFAULT
        } else {
            interFont ?: cairoFont ?: Typeface.DEFAULT
        }
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)

        val titlePaint = makeTextPaint(baseTypeface, 20f, COLOR_TEXT_PRIMARY, bold = true)
        val h1Paint = makeTextPaint(baseTypeface, 16f, COLOR_TEXT_PRIMARY, bold = true)
        val h2Paint = makeTextPaint(baseTypeface, 13.5f, COLOR_TEXT_PRIMARY, bold = true)
        val sectionHeaderPaint = makeTextPaint(baseTypeface, 10.5f, COLOR_ACCENT, bold = true)
        val bodyPaint = makeTextPaint(baseTypeface, 11.5f, COLOR_TEXT_PRIMARY, bold = false)
        val bodyCheckedPaint = makeTextPaint(baseTypeface, 11.5f, COLOR_TEXT_MUTED, bold = false).apply {
            isStrikeThruText = true
        }
        val metaPaint = makeTextPaint(baseTypeface, 9.5f, COLOR_TEXT_SECONDARY, bold = false)
        val footerPaint = makeTextPaint(baseTypeface, 9f, COLOR_TEXT_MUTED, bold = false)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_DIVIDER
            strokeWidth = 0.8f
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT
            style = Paint.Style.FILL
        }
        val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SECONDARY
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val boxCheckedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_CHECK_DONE
            style = Paint.Style.FILL
        }
        val checkMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TAG_BG
            style = Paint.Style.FILL
        }

        val document = PdfDocument()
        val writer = PageWriter(
            document = document,
            footerPaint = footerPaint,
            dividerPaint = dividerPaint,
            strings = strings,
            isRtlDoc = isRtlDoc
        )
        writer.startNewPage()

        // 1. Title
        val titleText = note.title.trim().ifBlank { strings.untitledNote }
        val titleRtl = resolveDirection(titleText, isRtlDoc)
        writer.drawLayout(
            layout = createStaticLayout(titleText, titlePaint, CONTENT_WIDTH, titleRtl, 1.2f),
            x = MARGIN_H,
            spacingAfter = 8f
        )

        // 2. Metadata line (Folder · Due Date)
        val metaParts = buildList {
            if (note.folder.isNotBlank()) add(note.folder.trim())
            note.dueDateEpochDay?.let { epochDay ->
                val dateStr = strings.formatShortDate(CalendarDate.fromEpochDay(epochDay))
                val timeStr = CalendarDate.formatTimeMinutes(note.dueTimeMinutes)
                add(if (timeStr.isNotEmpty()) "$dateStr · $timeStr" else dateStr)
            }
        }
        if (metaParts.isNotEmpty()) {
            val metaLine = metaParts.joinToString("  •  ")
            writer.drawLayout(
                layout = createStaticLayout(metaLine, metaPaint, CONTENT_WIDTH, isRtlDoc, 1.25f),
                x = MARGIN_H,
                spacingAfter = 8f
            )
        }

        // 3. Tags row
        if (note.tags.isNotEmpty()) {
            val tagsText = note.tags.joinToString("   ") { "#$it" }
            val tagsLayout = createStaticLayout(tagsText, metaPaint, CONTENT_WIDTH - 16, isRtlDoc, 1.3f)
            val boxHeight = tagsLayout.height + 12f
            writer.ensureSpace(boxHeight + 8f)
            val rect = RectF(MARGIN_H, writer.cursorY, MARGIN_H + CONTENT_WIDTH, writer.cursorY + boxHeight)
            writer.canvas.drawRoundRect(rect, 6f, 6f, tagBgPaint)
            writer.canvas.save()
            writer.canvas.translate(MARGIN_H + 8f, writer.cursorY + 6f)
            tagsLayout.draw(writer.canvas)
            writer.canvas.restore()
            writer.cursorY += boxHeight + 10f
        }

        // Header divider
        writer.ensureSpace(12f)
        writer.canvas.drawLine(MARGIN_H, writer.cursorY, MARGIN_H + CONTENT_WIDTH, writer.cursorY, dividerPaint)
        writer.cursorY += 14f

        // 4. Formatted Note Body (H1, H2, Bullets, **bold**, paragraphs)
        if (note.content.isNotBlank()) {
            val lines = note.content.replace("\r\n", "\n").split("\n")
            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) {
                    writer.cursorY += 8f
                    continue
                }

                when {
                    trimmed.startsWith("# ") -> {
                        val heading = trimmed.removePrefix("# ").trim()
                        val rtl = resolveDirection(heading, isRtlDoc)
                        writer.cursorY += 4f
                        writer.drawLayout(
                            layout = createStaticLayout(heading, h1Paint, CONTENT_WIDTH, rtl, 1.25f),
                            x = MARGIN_H,
                            spacingAfter = 6f
                        )
                    }

                    trimmed.startsWith("## ") -> {
                        val heading = trimmed.removePrefix("## ").trim()
                        val rtl = resolveDirection(heading, isRtlDoc)
                        writer.cursorY += 3f
                        writer.drawLayout(
                            layout = createStaticLayout(heading, h2Paint, CONTENT_WIDTH, rtl, 1.25f),
                            x = MARGIN_H,
                            spacingAfter = 5f
                        )
                    }

                    trimmed.startsWith("- ") || trimmed.startsWith("• ") || trimmed.startsWith("* ") -> {
                        val bulletBody = trimmed.drop(2).trim()
                        val styled = parseInlineBold(bulletBody, boldTypeface)
                        val rtl = resolveDirection(bulletBody, isRtlDoc)
                        val indent = 16f
                        val textWidth = (CONTENT_WIDTH - indent).toInt()
                        val layout = createStaticLayout(styled, bodyPaint, textWidth, rtl, 1.35f)
                        val textX = if (rtl) MARGIN_H else MARGIN_H + indent
                        val dotCenterX = if (rtl) {
                            MARGIN_H + CONTENT_WIDTH - 6f
                        } else {
                            MARGIN_H + 6f
                        }
                        writer.drawDecoratedLayout(
                            layout = layout,
                            textX = textX,
                            spacingAfter = 4f
                        ) { canvas, topY ->
                            val firstLineMidY = topY + (layout.getLineBaseline(0) - 3.5f)
                            canvas.drawCircle(dotCenterX, firstLineMidY, 2.4f, accentPaint)
                        }
                    }

                    else -> {
                        val styled = parseInlineBold(rawLine, boldTypeface)
                        val rtl = resolveDirection(rawLine, isRtlDoc)
                        writer.drawLayout(
                            layout = createStaticLayout(styled, bodyPaint, CONTENT_WIDTH, rtl, 1.38f),
                            x = MARGIN_H,
                            spacingAfter = 6f
                        )
                    }
                }
            }
        }

        // 5. Checklist section
        val visibleChecklist = note.checklist.filter { it.text.isNotBlank() }
        if (visibleChecklist.isNotEmpty()) {
            writer.ensureSpace(32f)
            writer.cursorY += 8f
            writer.canvas.drawLine(MARGIN_H, writer.cursorY, MARGIN_H + CONTENT_WIDTH, writer.cursorY, dividerPaint)
            writer.cursorY += 12f

            writer.drawLayout(
                layout = createStaticLayout(
                    strings.checklist.uppercase(Locale.getDefault()),
                    sectionHeaderPaint,
                    CONTENT_WIDTH,
                    isRtlDoc,
                    1.2f
                ),
                x = MARGIN_H,
                spacingAfter = 8f
            )

            val boxSize = 11f
            val boxGap = 10f
            val itemTextWidth = (CONTENT_WIDTH - boxSize - boxGap).toInt()

            for (item in visibleChecklist) {
                val rtl = resolveDirection(item.text, isRtlDoc)
                val paint = if (item.isChecked) bodyCheckedPaint else bodyPaint
                val layout = createStaticLayout(item.text.trim(), paint, itemTextWidth, rtl, 1.35f)
                val textX = if (rtl) MARGIN_H else MARGIN_H + boxSize + boxGap
                val boxLeft = if (rtl) MARGIN_H + CONTENT_WIDTH - boxSize else MARGIN_H

                writer.drawDecoratedLayout(
                    layout = layout,
                    textX = textX,
                    spacingAfter = 6f
                ) { canvas, topY ->
                    val boxTop = topY + 2f
                    val boxRect = RectF(boxLeft, boxTop, boxLeft + boxSize, boxTop + boxSize)
                    if (item.isChecked) {
                        canvas.drawRoundRect(boxRect, 2.5f, 2.5f, boxCheckedPaint)
                        canvas.drawLine(
                            boxLeft + 2.5f,
                            boxTop + 5.7f,
                            boxLeft + 4.7f,
                            boxTop + 8.1f,
                            checkMarkPaint
                        )
                        canvas.drawLine(
                            boxLeft + 4.7f,
                            boxTop + 8.1f,
                            boxLeft + 8.6f,
                            boxTop + 3.2f,
                            checkMarkPaint
                        )
                    } else {
                        canvas.drawRoundRect(boxRect, 2.5f, 2.5f, boxStrokePaint)
                    }
                }
            }
        }

        writer.finishCurrentPage()
        return document
    }

    private class PageWriter(
        private val document: PdfDocument,
        private val footerPaint: TextPaint,
        private val dividerPaint: Paint,
        private val strings: AppStrings,
        private val isRtlDoc: Boolean
    ) {
        private var currentPage: PdfDocument.Page? = null
        var pageNumber: Int = 0
            private set
        var cursorY: Float = MARGIN_TOP

        val canvas: Canvas
            get() = requireNotNull(currentPage).canvas

        fun startNewPage() {
            finishCurrentPage()
            pageNumber += 1
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = document.startPage(info)
            cursorY = MARGIN_TOP
        }

        fun ensureSpace(requiredHeight: Float) {
            if (cursorY + requiredHeight > MAX_Y && cursorY > MARGIN_TOP) {
                startNewPage()
            }
        }

        fun drawLayout(layout: StaticLayout, x: Float, spacingAfter: Float) {
            drawDecoratedLayout(layout = layout, textX = x, spacingAfter = spacingAfter, decoration = null)
        }

        fun drawDecoratedLayout(
            layout: StaticLayout,
            textX: Float,
            spacingAfter: Float,
            decoration: ((Canvas, Float) -> Unit)?
        ) {
            val totalHeight = layout.height.toFloat()
            val fullPageAvailable = MAX_Y - MARGIN_TOP

            // Fast path: fits on remaining page space
            if (cursorY + totalHeight <= MAX_Y) {
                decoration?.invoke(canvas, cursorY)
                canvas.save()
                canvas.translate(textX, cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += totalHeight + spacingAfter
                return
            }

            // Fits cleanly on a fresh page
            if (totalHeight <= fullPageAvailable) {
                startNewPage()
                decoration?.invoke(canvas, cursorY)
                canvas.save()
                canvas.translate(textX, cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += totalHeight + spacingAfter
                return
            }

            // Very long paragraph taller than a single page: paginate line-by-line
            var lineIndex = 0
            val lineCount = layout.lineCount
            var drewDecoration = false
            while (lineIndex < lineCount) {
                val firstLineHeight = (layout.getLineBottom(lineIndex) - layout.getLineTop(lineIndex)).toFloat()
                if (cursorY + firstLineHeight > MAX_Y) {
                    startNewPage()
                }
                val sliceStartLine = lineIndex
                val sliceTopPx = layout.getLineTop(sliceStartLine)
                val availableHeight = MAX_Y - cursorY

                while (lineIndex < lineCount) {
                    val sliceHeight = (layout.getLineBottom(lineIndex) - sliceTopPx).toFloat()
                    if (sliceHeight > availableHeight && lineIndex > sliceStartLine) {
                        break
                    }
                    lineIndex++
                }
                val sliceBottomPx = layout.getLineBottom(lineIndex - 1)
                val drawnHeight = (sliceBottomPx - sliceTopPx).toFloat()

                if (!drewDecoration) {
                    decoration?.invoke(canvas, cursorY)
                    drewDecoration = true
                }

                canvas.save()
                canvas.clipRect(textX, cursorY, textX + layout.width.toFloat(), cursorY + drawnHeight)
                canvas.translate(textX, cursorY - sliceTopPx.toFloat())
                layout.draw(canvas)
                canvas.restore()

                cursorY += drawnHeight
                if (lineIndex < lineCount) {
                    startNewPage()
                }
            }
            cursorY += spacingAfter
        }

        fun finishCurrentPage() {
            val page = currentPage ?: return
            val c = page.canvas
            val footerLineY = PAGE_HEIGHT - 36f
            c.drawLine(MARGIN_H, footerLineY, MARGIN_H + CONTENT_WIDTH, footerLineY, dividerPaint)

            val footerText = "${strings.pdfPageLabel} $pageNumber"
            val footerLayout = createStaticLayout(footerText, footerPaint, CONTENT_WIDTH, isRtlDoc, 1.0f)
            c.save()
            c.translate(MARGIN_H, footerLineY + 6f)
            footerLayout.draw(c)
            c.restore()

            document.finishPage(page)
            currentPage = null
        }
    }

    private fun makeTextPaint(
        baseTypeface: Typeface,
        sizePt: Float,
        colorInt: Int,
        bold: Boolean
    ): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = if (bold) Typeface.create(baseTypeface, Typeface.BOLD) else baseTypeface
            isFakeBoldText = bold
            textSize = sizePt
            color = colorInt
        }
    }

    private fun createStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        isRtl: Boolean,
        lineSpacingMult: Float
    ): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(32)
        val direction = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(direction)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
    }

    private fun parseInlineBold(raw: String, boldTypeface: Typeface): CharSequence {
        val regex = Regex("\\*\\*(.+?)\\*\\*")
        val matches = regex.findAll(raw).toList()
        if (matches.isEmpty()) return raw

        val builder = SpannableStringBuilder()
        var lastIndex = 0
        for (match in matches) {
            if (match.range.first > lastIndex) {
                builder.append(raw.substring(lastIndex, match.range.first))
            }
            val boldStart = builder.length
            builder.append(match.groupValues[1])
            builder.setSpan(
                StyleSpan(Typeface.BOLD),
                boldStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            lastIndex = match.range.last + 1
        }
        if (lastIndex < raw.length) {
            builder.append(raw.substring(lastIndex))
        }
        return builder
    }

    private fun resolveDirection(text: String, defaultRtl: Boolean): Boolean {
        for (ch in text) {
            if (isRtlChar(ch)) return true
            if (ch in 'A'..'Z' || ch in 'a'..'z') return false
        }
        return defaultRtl
    }

    private fun containsRtlScript(text: String): Boolean = text.any { isRtlChar(it) }

    private fun isRtlChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0590..0x08FF ||
            code in 0xFB1D..0xFDFF ||
            code in 0xFE70..0xFEFF
    }
}
