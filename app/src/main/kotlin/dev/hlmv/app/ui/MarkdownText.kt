package dev.hlmv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * Pragmatic GitHub-flavored markdown subset renderer for release notes:
 * headings, paragraphs, tables, lists, blockquotes, fenced code (` ``` ` / `~~~`),
 * horizontal rules, and inline bold/italic/code/strikethrough/links.
 */
@Composable
fun MarkdownBody(
    markdown: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = remember(markdown) { markdown.lines() }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
    ) {
        var i = 0
        while (i < lines.size) {
            val trimmed = lines[i].trim()
            when {
                trimmed.isEmpty() -> i++

                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                    val fence = trimmed.take(3)
                    i++
                    val code = StringBuilder()
                    while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                        code.appendLine(lines[i])
                        i++
                    }
                    if (i < lines.size) i++
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = code.toString().trimEnd('\n'),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                isHeading(trimmed) -> {
                    val level = trimmed.takeWhile { it == '#' }.length
                    val text = trimmed.drop(level).trim()
                    val style = when (level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Box(Modifier.padding(top = 6.dp)) {
                        MarkdownInlineText(text, style, onOpenUrl)
                    }
                    i++
                }

                isHorizontalRule(trimmed) -> {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    i++
                }

                trimmed.startsWith("|") -> {
                    val tableLines = mutableListOf<String>()
                    while (i < lines.size && lines[i].trim().startsWith("|")) {
                        tableLines.add(lines[i])
                        i++
                    }
                    MarkdownTable(tableLines, onOpenUrl)
                }

                trimmed.startsWith(">") -> {
                    val quote = StringBuilder()
                    while (i < lines.size && lines[i].trim().startsWith(">")) {
                        if (quote.isNotEmpty()) quote.append(' ')
                        quote.append(lines[i].trim().removePrefix(">").trim())
                        i++
                    }
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            MarkdownInlineText(
                                quote.toString(),
                                MaterialTheme.typography.bodyMedium,
                                onOpenUrl,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                listMarker(trimmed) != null -> {
                    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                        while (i < lines.size && listMarker(lines[i].trim()) != null) {
                            val (marker, content) = listMarker(lines[i].trim())!!
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    text = marker,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(22.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    MarkdownInlineText(content, MaterialTheme.typography.bodyMedium, onOpenUrl)
                                }
                            }
                            i++
                        }
                    }
                }

                else -> {
                    val paragraph = StringBuilder()
                    while (i < lines.size) {
                        val current = lines[i].trim()
                        if (current.isEmpty() || isBlockStart(current)) break
                        if (paragraph.isNotEmpty()) paragraph.append(' ')
                        paragraph.append(current)
                        i++
                    }
                    MarkdownInlineText(paragraph.toString(), MaterialTheme.typography.bodyMedium, onOpenUrl)
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(tableLines: List<String>, onOpenUrl: (String) -> Unit) {
    val separatorCells = Regex(":?-{2,}:?")
    val rows = tableLines
        .map { line ->
            line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
        }
        .filterNot { row -> row.all { cell -> separatorCells.matches(cell) } }
    if (rows.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (rowIndex == 1) 0.7f else 0.3f
                    )
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
            ) {
                row.forEach { cell ->
                    Box(
                        Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        MarkdownInlineText(
                            cell,
                            if (rowIndex == 0) {
                                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            } else {
                                MaterialTheme.typography.bodySmall
                            },
                            onOpenUrl
                        )
                    }
                }
            }
        }
    }
}

private fun isHeading(trimmed: String): Boolean =
    trimmed.startsWith("#") && trimmed.takeWhile { it == '#' }.length in 1..6 &&
        trimmed.dropWhile { it == '#' }.firstOrNull() == ' '

private fun isHorizontalRule(trimmed: String): Boolean =
    trimmed.length >= 3 && trimmed.all { it == '-' || it == '*' || it == '_' || it == ' ' } &&
        trimmed.any { it == '-' }

private fun isBlockStart(trimmed: String): Boolean =
    isHeading(trimmed) || isHorizontalRule(trimmed) ||
        trimmed.startsWith("```") || trimmed.startsWith("~~~") ||
        trimmed.startsWith("|") || trimmed.startsWith(">") ||
        listMarker(trimmed) != null

private fun listMarker(trimmed: String): Pair<String, String>? {
    val bullet = Regex("""^[-*+]\s+(.*)""").matchEntire(trimmed)
    if (bullet != null) return "•" to bullet.groupValues[1]
    val numbered = Regex("""^(\d+)[.)]\s+(.*)""").matchEntire(trimmed)
    if (numbered != null) return "${numbered.groupValues[1]}." to numbered.groupValues[2]
    return null
}

@Composable
private fun MarkdownInlineText(
    text: String,
    style: TextStyle,
    onOpenUrl: (String) -> Unit,
    color: Color = Color.Unspecified
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val annotated = remember(text, linkColor, codeBackground) {
        buildMarkdownInline(text, linkColor, codeBackground)
    }
    // ClickableText does not apply LocalContentColor like Text does, so resolve
    // the color explicitly or unspecified styles render near-black on dark cards.
    val contentColor = if (color == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurface
    } else {
        color
    }
    @Suppress("DEPRECATION")
    ClickableText(
        text = annotated,
        style = style.copy(color = contentColor),
        onClick = { offset ->
            annotated.getStringAnnotations("URL", offset, offset)
                .firstOrNull()?.let { onOpenUrl(it.item) }
        }
    )
}

private fun buildMarkdownInline(text: String, linkColor: Color, codeBackground: Color): AnnotatedString =
    buildAnnotatedString {
        fun appendParsed(s: String) {
            var i = 0
            while (i < s.length) {
                when {
                    s.startsWith("![", i) -> {
                        val closeAlt = s.indexOf(']', i + 2)
                        val closeParen = if (closeAlt >= 0) s.indexOf(')', closeAlt) else -1
                        if (closeAlt >= 0 && closeParen > closeAlt && s.getOrNull(closeAlt + 1) == '(') {
                            append(s.substring(i + 2, closeAlt))
                            i = closeParen + 1
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    s.startsWith("**", i) || s.startsWith("__", i) -> {
                        val marker = s.substring(i, i + 2)
                        val end = s.indexOf(marker, i + 2)
                        if (end > i + 2) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                appendParsed(s.substring(i + 2, end))
                            }
                            i = end + 2
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    s.startsWith("~~", i) -> {
                        val end = s.indexOf("~~", i + 2)
                        if (end > i + 2) {
                            withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                                appendParsed(s.substring(i + 2, end))
                            }
                            i = end + 2
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    s[i] == '`' -> {
                        val end = s.indexOf('`', i + 1)
                        if (end > i + 1) {
                            withStyle(
                                SpanStyle(
                                    fontFamily = FontFamily.Monospace,
                                    background = codeBackground
                                )
                            ) {
                                append(s.substring(i + 1, end))
                            }
                            i = end + 1
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    s[i] == '[' -> {
                        val closeText = s.indexOf(']', i + 1)
                        val closeParen = if (closeText >= 0) s.indexOf(')', closeText) else -1
                        if (closeText > i + 1 && closeParen > closeText + 1 && s.getOrNull(closeText + 1) == '(') {
                            val url = s.substring(closeText + 2, closeParen).trim()
                            pushStringAnnotation("URL", url)
                            withStyle(
                                SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            ) {
                                appendParsed(s.substring(i + 1, closeText))
                            }
                            pop()
                            i = closeParen + 1
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    (s.startsWith("http://", i) || s.startsWith("https://", i)) -> {
                        var end = i
                        while (end < s.length && !s[end].isWhitespace() && s[end] != '<' && s[end] != '[') end++
                        var urlEnd = end
                        while (urlEnd > i && s[urlEnd - 1] in ".,;:!?") urlEnd--
                        val url = s.substring(i, urlEnd)
                        pushStringAnnotation("URL", url)
                        withStyle(
                            SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        ) {
                            append(url)
                        }
                        pop()
                        append(s.substring(urlEnd, end))
                        i = end
                    }
                    s[i] == '*' && s.getOrNull(i + 1) != '*' -> {
                        val end = s.indexOf('*', i + 1)
                        if (end > i + 1) {
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                appendParsed(s.substring(i + 1, end))
                            }
                            i = end + 1
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    s[i] == '_' && (i == 0 || s[i - 1].isWhitespace() || s[i - 1] in "([\"'") -> {
                        val end = s.indexOf('_', i + 1)
                        if (end > i + 1) {
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                appendParsed(s.substring(i + 1, end))
                            }
                            i = end + 1
                        } else {
                            append(s[i])
                            i++
                        }
                    }
                    else -> {
                        append(s[i])
                        i++
                    }
                }
            }
        }
        appendParsed(text)
    }
