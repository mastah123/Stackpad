package com.stackpad.app.ui.editor.blocks

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.stackpad.app.data.model.LineSpacing
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextFont
import com.stackpad.app.data.model.TextLevel
import com.stackpad.app.domain.text.FormatSpans
import com.stackpad.app.ui.theme.TextColors
import com.stackpad.app.ui.theme.TextHighlights
import com.stackpad.app.ui.theme.family
import com.stackpad.app.ui.theme.textStyle

/** How each kind of span looks in the current theme, for [RichTextTransformation]. */
class SpanLooks(
    val styles: Map<SpanType, SpanStyle>,
    val lineHeights: Map<SpanType, TextUnit>,
    val headingLineHeights: Map<SpanType, TextUnit>,
)

@Composable
fun rememberSpanLooks(): SpanLooks {
    val typography = MaterialTheme.typography
    val highlights = (1..FormatSpans.HIGHLIGHT_COUNT).mapNotNull { index ->
        val color = TextHighlights.background(index) ?: return@mapNotNull null
        FormatSpans.highlightType(index)!! to SpanStyle(background = color)
    }
    val textColors = (1..FormatSpans.COLOR_COUNT).mapNotNull { index ->
        val color = TextColors.text(index) ?: return@mapNotNull null
        FormatSpans.colorType(index)!! to SpanStyle(color = color)
    }
    val styles = remember(typography, highlights, textColors) {
        mapOf(
            SpanType.H1 to TextLevel.H1.textStyle(typography).toSpanStyle(),
            SpanType.H2 to TextLevel.H2.textStyle(typography).toSpanStyle(),
            SpanType.H3 to TextLevel.H3.textStyle(typography).toSpanStyle(),
        ) + TextFont.values().mapNotNull { font ->
            val type = FormatSpans.fontType(font) ?: return@mapNotNull null
            font.family()?.let { type to SpanStyle(fontFamily = it) }
        } + highlights + textColors
    }
    val lineHeights = remember {
        LineSpacing.values().mapNotNull { spacing ->
            val type = FormatSpans.lineType(spacing) ?: return@mapNotNull null
            spacing.multiplier?.let { type to it.em }
        }.toMap()
    }
    val headingLineHeights = remember(typography) {
        mapOf(
            SpanType.H1 to TextLevel.H1.textStyle(typography).lineHeight,
            SpanType.H2 to TextLevel.H2.textStyle(typography).lineHeight,
            SpanType.H3 to TextLevel.H3.textStyle(typography).lineHeight,
        )
    }
    return remember(styles, lineHeights, headingLineHeights) { SpanLooks(styles, lineHeights, headingLineHeights) }
}
