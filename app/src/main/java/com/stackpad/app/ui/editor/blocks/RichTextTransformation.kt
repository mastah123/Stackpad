package com.stackpad.app.ui.editor.blocks

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.text.FormatSpans
import com.stackpad.app.data.model.LineFormat
import com.stackpad.app.data.model.LineKind
import com.stackpad.app.domain.text.HexColors
import com.stackpad.app.domain.text.LineFormats
import com.stackpad.app.domain.text.UrlUtils

/** Width of one list level; the text of a list line starts one level in, with its marker just before it. */
internal val LIST_INDENT = 24.sp

/** Text of a quote line starts this far in, after the bar. */
internal val QUOTE_INDENT = 16.sp

private const val ZERO_WIDTH = '\u200B'

/**
 * Renders bold/italic/underline spans, shows hex colors (#1A2B3C) on their own color and highlights
 * detected URLs while the text stays editable. The text itself is unchanged, so offsets map one-to-one.
 */
class RichTextTransformation(
    private val spans: List<TextSpan>,
    private val linkColor: Color,
    /** Looks of the spans that depend on the theme: headings, fonts and highlights. */
    private val styles: Map<SpanType, SpanStyle> = emptyMap(),
    /** Line height of each line-spacing span. */
    private val lineHeights: Map<SpanType, TextUnit> = emptyMap(),
    /** Format of each line (bullets, numbers, levels). Empty when no line is a list line. */
    private val lines: List<LineFormat> = emptyList(),
    /** Color of the text of a ticked task. */
    private val doneColor: Color = Color.Unspecified,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        // With list lines every line is a paragraph of its own (so it can be indented); the line breaks are then shown
        // as zero-width marks, because a line break at the end of a paragraph would add an empty line.
        val paragraphs = lines.any { LineFormats.isFormatted(it.kind) }
        val lastLineEmpty = raw.isEmpty() || raw.endsWith('\n')
        val shown = if (paragraphs) raw.replace('\n', ZERO_WIDTH) + (if (lastLineEmpty) ZERO_WIDTH.toString() else "") else raw
        val styled = buildAnnotatedString {
            append(shown)
            spans.forEach { span ->
                val start = span.start.coerceIn(0, raw.length)
                val end = span.end.coerceIn(0, raw.length)
                if (end <= start) return@forEach
                if (FormatSpans.isLine(span.type)) {
                    if (paragraphs) return@forEach // part of each line's paragraph below
                    val height = lineHeights[span.type] ?: return@forEach
                    // The paragraph includes its line break, so neighbouring lines never overlap.
                    addStyle(ParagraphStyle(lineHeight = height), start, minOf(end + 1, raw.length))
                } else {
                    // A heading is only a bigger font here. Giving its line its own paragraph made every line break
                    // around it an extra empty line; the field's line height decides the room instead (see TextBlockView).
                    addStyle(span.type.toSpanStyle(), start, end)
                }
            }
            if (paragraphs) addLineParagraphs(raw, lastLineEmpty)
            // Hex colors such as #1A2B3C show on their own color; the letters turn black or white to stay readable.
            HexColors.find(raw).forEach { hex ->
                addStyle(
                    SpanStyle(
                        background = Color(0xFF000000.toInt() or hex.rgb),
                        color = Color(0xFF000000.toInt() or HexColors.readableTextOn(hex.rgb)),
                    ),
                    hex.start,
                    hex.end,
                )
            }
            UrlUtils.findUrls(raw).forEach { url ->
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    url.start,
                    url.end,
                )
            }
        }
        if (!paragraphs) return TransformedText(styled, OffsetMapping.Identity)
        // Same length as the text, plus the mark of an empty last line, which the caret still belongs in front of.
        return TransformedText(styled, object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset
            override fun transformedToOriginal(offset: Int): Int = offset.coerceAtMost(raw.length)
        })
    }

    /** One paragraph per line: indented by its level when it is a list line, with the line spacing chosen for it. */
    private fun AnnotatedString.Builder.addLineParagraphs(raw: String, lastLineEmpty: Boolean) {
        val formats = LineFormats.padded(lines, raw)
        val rows = raw.split('\n')
        var start = 0
        rows.forEachIndexed { index, row ->
            val end = start + row.length
            val isLast = index == rows.lastIndex
            val paragraphEnd = if (!isLast) end + 1 else if (lastLineEmpty) end + 1 else end
            if (paragraphEnd > start) {
                val format = formats[index]
                val indent = when {
                    LineFormats.isIndentable(format.kind) -> LIST_INDENT * (format.indent + 1)
                    format.kind == LineKind.QUOTE -> QUOTE_INDENT
                    else -> 0.sp
                }
                val spacing = spans.firstOrNull {
                    FormatSpans.isLine(it.type) && it.start <= start && it.end > start
                }?.let { lineHeights[it.type] } ?: TextUnit.Unspecified
                addStyle(ParagraphStyle(textIndent = TextIndent(indent, indent), lineHeight = spacing), start, paragraphEnd)
                if (end > start) {
                    if (format.kind == LineKind.QUOTE) addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                    if (format.kind == LineKind.TASK && format.checked) {
                        addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = doneColor), start, end)
                    }
                }
            }
            start = end + 1
        }
    }

    private fun SpanType.toSpanStyle(): SpanStyle = when (this) {
        SpanType.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
        SpanType.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
        SpanType.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
        SpanType.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        else -> styles[this] ?: SpanStyle()
    }
}
