package com.example.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * Renders lightweight Notion-style markdown formatting:
 * - `# Heading 1`
 * - `## Heading 2`
 * - `- bullet` or `* bullet` -> `• bullet`
 * - `**bold text**`
 */
@Composable
fun FormattedNoteText(
    rawText: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val styled = remember(rawText, color, accentColor) {
        buildFormattedAnnotatedString(rawText, accentColor)
    }

    Text(
        text = styled,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

private fun buildFormattedAnnotatedString(
    raw: String,
    bulletAccent: Color
): AnnotatedString = buildAnnotatedString {
    val lines = raw.lines()
    lines.forEachIndexed { index, line ->
        when {
            line.startsWith("# ") -> {
                withStyle(
                    SpanStyle(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    appendInlineFormatted(line.removePrefix("# "), bulletAccent)
                }
            }
            line.startsWith("## ") -> {
                withStyle(
                    SpanStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    appendInlineFormatted(line.removePrefix("## "), bulletAccent)
                }
            }
            line.startsWith("- ") || line.startsWith("* ") -> {
                withStyle(SpanStyle(color = bulletAccent, fontWeight = FontWeight.Bold)) {
                    append("• ")
                }
                appendInlineFormatted(line.drop(2), bulletAccent)
            }
            else -> {
                appendInlineFormatted(line, bulletAccent)
            }
        }
        if (index < lines.lastIndex) {
            append("\n")
        }
    }
}

private val mentionRegex = Regex("""@\[([^\]]+)\]""")

private fun AnnotatedString.Builder.appendInlineFormatted(text: String, accent: Color) {
    var cursor = 0
    while (cursor < text.length) {
        val boldStart = text.indexOf("**", cursor)
        val mentionMatch = mentionRegex.find(text, cursor)
        val mentionStart = mentionMatch?.range?.first ?: -1

        val nextIsMention = mentionStart != -1 && (boldStart == -1 || mentionStart < boldStart)
        if (nextIsMention && mentionMatch != null) {
            if (mentionStart > cursor) {
                append(text.substring(cursor, mentionStart))
            }
            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
                append("@${mentionMatch.groupValues[1]}")
            }
            cursor = mentionMatch.range.last + 1
        } else if (boldStart != -1) {
            val boldEnd = text.indexOf("**", boldStart + 2)
            if (boldEnd == -1) {
                append(text.substring(cursor))
                break
            }
            if (boldStart > cursor) {
                append(text.substring(cursor, boldStart))
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(text.substring(boldStart + 2, boldEnd))
            }
            cursor = boldEnd + 2
        } else {
            append(text.substring(cursor))
            break
        }
    }
}
