package com.stackpad.app.ui.editor.blocks

import com.stackpad.app.ui.components.keepCaretVisible
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import com.stackpad.app.data.model.LineKind
import com.stackpad.app.domain.text.ListTyping
import com.stackpad.app.domain.text.ListMarkers
import com.stackpad.app.domain.text.LineFormats
import com.stackpad.app.data.model.LineFormat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.stackpad.app.data.model.LineSpacing
import com.stackpad.app.domain.text.FormatSpans
import com.stackpad.app.domain.text.HeadingSpans
import com.stackpad.app.domain.text.LatexSymbols
import com.stackpad.app.domain.text.MarkdownPaste
import com.stackpad.app.domain.text.ScriptMode
import com.stackpad.app.domain.text.ScriptText
import com.stackpad.app.ui.theme.TextColors
import com.stackpad.app.ui.theme.TextHighlights
import com.stackpad.app.ui.theme.family
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextLevel
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextFont
import com.stackpad.app.domain.text.UrlUtils
import com.stackpad.app.ui.theme.textStyle

/**
 * A run of text lines in one field: Enter adds a line, any line can be a heading, and text can have
 * inline bold/italic/underline. URLs are highlighted and open when tapped.
 */
@Composable
fun TextBlockView(
    block: TextBlock,
    placeholder: String?,
    requestFocus: Boolean,
    focusCaret: Int?,
    onFocusHandled: () -> Unit,
    onTextChange: (text: String, caret: Int) -> Unit,
    onSelectionChange: (start: Int, end: Int) -> Unit,
    onBackspaceAtStart: () -> Unit,
    /** New formats for the lines (Enter or Backspace on a list line changes the list, not the text). */
    onLinesChange: (List<LineFormat>) -> Unit,
    /** A tap on the tick box of the task on this line. */
    onToggleTask: (lineIndex: Int) -> Unit,
    /** Tab / Shift+Tab: moves the selected list lines one level. True when it did something. */
    onIndent: (start: Int, end: Int, delta: Int) -> Boolean,
    onOpenUrl: (String) -> Unit,
    scriptMode: ScriptMode?,
    onPasteMarkdown: (at: Int, markdown: String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var value by remember(block.id) { mutableStateOf(TextFieldValue(block.text)) }
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentOnOpenUrl by rememberUpdatedState(onOpenUrl)
    val currentText by rememberUpdatedState(block.text)

    LaunchedEffect(block.text) {
        if (value.text != block.text) value = TextFieldValue(block.text, TextRange(block.text.length))
    }
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            val caret = (focusCaret ?: block.text.length).coerceIn(0, block.text.length)
            value = TextFieldValue(block.text, TextRange(caret))
            runCatching { focusRequester.requestFocus() }
            onFocusHandled()
        }
    }

    val typography = MaterialTheme.typography
    val highlights = (1..FormatSpans.HIGHLIGHT_COUNT).mapNotNull { index ->
        val color = TextHighlights.background(index) ?: return@mapNotNull null
        FormatSpans.highlightType(index)!! to SpanStyle(background = color)
    }
    val textColors = (1..FormatSpans.COLOR_COUNT).mapNotNull { index ->
        val color = TextColors.text(index) ?: return@mapNotNull null
        FormatSpans.colorType(index)!! to SpanStyle(color = color)
    }
    val spanStyles = remember(typography, highlights, textColors) {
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
    val transformation = remember(block.spans, block.lines, colors.primary, spanStyles) {
        RichTextTransformation(block.spans, colors.primary, spanStyles, lineHeights, block.lines, colors.onSurfaceVariant)
    }
    // Body lines have the body line height (scaled with the text size). A block with a heading lets the font decide
    // instead, so each line is as tall as its own text: a heading is no more spaced out than a normal line.
    val baseStyle = TextLevel.PARAGRAPH.textStyle(typography)
    val fontSize = baseStyle.fontSize * block.size.scale
    val hasHeading = block.spans.any { HeadingSpans.isHeading(it.type) }
    val textStyle = baseStyle.copy(
        color = colors.onSurface,
        fontSize = fontSize,
        lineHeight = if (hasHeading) TextUnit.Unspecified else baseStyle.lineHeight * block.size.scale,
    )

    val markers = remember(block.text, block.lines) { ListMarkers.forLines(block.text, block.lines) }
    val lineFormats = remember(block.text, block.lines) { LineFormats.padded(block.lines, block.text) }
    val textMeasurer = rememberTextMeasurer()
    val markerStyle = textStyle.copy(color = colors.onSurfaceVariant, lineHeight = TextUnit.Unspecified)

    BasicTextField(
        value = value,
        onValueChange = onChange@{ pasted ->
            // Enter on an empty list line ends the list; Backspace at the start of a list line takes the bullet away.
            ListTyping.interpret(value.text, block.lines, pasted.text, pasted.selection.end)?.let { outcome ->
                value = TextFieldValue(outcome.text, TextRange(outcome.caret))
                onLinesChange(outcome.lines)
                return@onChange
            }
            // Markdown with lists, quotes, headings or code (such as Stackpad's own Copy) becomes blocks.
            MarkdownPaste.pastedPiece(value.text, pasted.text)?.let { (at, piece) ->
                if (onPasteMarkdown(at, piece)) return@onChange
            }
            // Pasted AI text with LaTeX ($x^2$) becomes readable symbols (x²).
            val math = LatexSymbols.convertPaste(value.text, pasted.text, pasted.selection.end)
            // With the Math chip's Xⁿ or Xₙ on, typed letters and digits are written small.
            val small = if (math == null && scriptMode != null) ScriptText.convertInsertion(value.text, pasted.text, scriptMode) else null
            val updated = when {
                math != null -> TextFieldValue(math.first, TextRange(math.second))
                small != null -> TextFieldValue(small, pasted.selection)
                else -> pasted
            }
            val textChanged = updated.text != value.text
            value = updated
            if (textChanged) onTextChange(updated.text, updated.selection.end)
            if (focused) onSelectionChange(updated.selection.min, updated.selection.max)
        },
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .keepCaretVisible(value.selection, layout, focused)
            .openLinksOnTap({ layout }, { currentText }, { currentOnOpenUrl(it) })
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) onSelectionChange(value.selection.min, value.selection.max)
            }
            .then(
                if (block.lines.any { it.kind == LineKind.TASK }) {
                    // A tap on a tick box ticks it; the text field never sees that touch.
                    Modifier.pointerInput(block.text, block.lines) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val result = layout ?: return@awaitEachGesture
                            val hit = lineSpots(block.text, LineFormats.padded(block.lines, block.text)).firstOrNull { spot ->
                                spot.format.kind == LineKind.TASK && taskBox(spot, result).inflate(10.dp.toPx()).contains(down.position)
                            } ?: return@awaitEachGesture
                            down.consume()
                            val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                            if (up != null) {
                                up.consume()
                                onToggleTask(hit.index)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Tab && event.type == KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent onIndent(value.selection.min, value.selection.max, if (event.isShiftPressed) -1 else 1)
                }
                if (event.key == Key.Backspace &&
                    event.type == KeyEventType.KeyDown &&
                    value.selection.collapsed &&
                    value.selection.start == 0
                ) {
                    onBackspaceAtStart()
                    true
                } else {
                    false
                }
            },
        textStyle = textStyle,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        cursorBrush = SolidColor(colors.primary),
        visualTransformation = transformation,
        onTextLayout = { layout = it },
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier.drawBehind {
                    val result = layout ?: return@drawBehind
                    if (block.lines.none { it.kind != LineKind.PARAGRAPH }) return@drawBehind
                    drawLineDecorations(
                        spots = lineSpots(block.text, lineFormats),
                        markers = markers,
                        layout = result,
                        textMeasurer = textMeasurer,
                        markerStyle = markerStyle,
                        boxColor = colors.primary,
                        checkColor = colors.onPrimary,
                        barColor = colors.outlineVariant,
                    )
                },
            ) {
                if (value.text.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = textStyle.copy(color = colors.onSurfaceVariant.copy(alpha = 0.6f)),
                    )
                }
                innerTextField()
            }
        },
    )
}
