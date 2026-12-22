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
import androidx.compose.ui.unit.TextUnit
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.text.FormatSpans
import com.stackpad.app.domain.text.HexColors
import com.stackpad.app.domain.text.UrlUtils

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
    /** Line height of a heading line (a heading's text is bigger than the body, so its lines need more room and the caret must fit them). */
    private val headingLineHeights: Map<SpanType, TextUnit> = emptyMap(),
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)
            spans.forEach { span ->
                val start = span.start.coerceIn(0, raw.length)
                val end = span.end.coerceIn(0, raw.length)
                if (end <= start) return@forEach
                if (FormatSpans.isLine(span.type)) {
                    val height = lineHeights[span.type] ?: return@forEach
                    // The paragraph includes its line break, so neighbouring lines never overlap.
                    addStyle(ParagraphStyle(lineHeight = height), start, minOf(end + 1, raw.length))
                } else {
                    addStyle(span.type.toSpanStyle(), start, end)
                    headingLineHeights[span.type]?.let { addStyle(ParagraphStyle(lineHeight = it), start, minOf(end + 1, raw.length)) }
                }
            }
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
        return TransformedText(styled, OffsetMapping.Identity)
    }

    private fun SpanType.toSpanStyle(): SpanStyle = when (this) {
        SpanType.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
        SpanType.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
        SpanType.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
        SpanType.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        else -> styles[this] ?: SpanStyle()
    }
}
