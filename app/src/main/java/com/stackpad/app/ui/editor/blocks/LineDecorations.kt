package com.stackpad.app.ui.editor.blocks

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stackpad.app.data.model.LineFormat
import com.stackpad.app.data.model.LineKind

/** One line of a text block: its number, format and where it starts and ends in the text. */
internal data class LineSpot(val index: Int, val format: LineFormat, val start: Int, val end: Int)

internal fun lineSpots(text: String, formats: List<LineFormat>): List<LineSpot> {
    var start = 0
    return text.split('\n').mapIndexed { index, row ->
        val spot = LineSpot(index, formats.getOrElse(index) { LineFormat() }, start, start + row.length)
        start += row.length + 1
        spot
    }
}

private val TICK_BOX = 18.dp
private val MARKER_GAP = 6.dp
private val QUOTE_BAR_WIDTH = 3.dp

/** The tick box of a task line, in the coordinates of the text. */
internal fun Density.taskBox(spot: LineSpot, layout: TextLayoutResult, box: Dp = TICK_BOX, gap: Dp = MARKER_GAP): Rect {
    val row = layout.getLineForOffset(spot.start.coerceAtMost(layout.layoutInput.text.length))
    val size = box.toPx()
    val textStart = LIST_INDENT.toPx() * (spot.format.indent + 1)
    val centerY = (layout.getLineTop(row) + layout.getLineBottom(row)) / 2f
    val left = textStart - gap.toPx() - size
    return Rect(left, centerY - size / 2f, left + size, centerY + size / 2f)
}

/**
 * What is drawn next to the lines, behind the text: the marker of a list line, the tick box of a task and the
 * bar of a quote. The text itself is indented by the paragraph of each line (see [RichTextTransformation]).
 */
internal fun DrawScope.drawLineDecorations(
    spots: List<LineSpot>,
    markers: List<String?>,
    layout: TextLayoutResult,
    textMeasurer: TextMeasurer,
    markerStyle: TextStyle,
    boxColor: Color,
    checkColor: Color,
    barColor: Color,
) {
    val textLength = layout.layoutInput.text.length
    for (spot in spots) {
        val label = markers.getOrNull(spot.index)
        when {
            label != null -> {
                val row = layout.getLineForOffset(spot.start.coerceAtMost(textLength))
                val measured = textMeasurer.measure(label, markerStyle)
                val textStart = LIST_INDENT.toPx() * (spot.format.indent + 1)
                val x = textStart - MARKER_GAP.toPx() - measured.size.width
                val y = layout.getLineBaseline(row) - measured.firstBaseline
                drawText(measured, topLeft = Offset(x, y))
            }
            spot.format.kind == LineKind.TASK -> {
                val box = taskBox(spot, layout)
                val corner = CornerRadius(3.dp.toPx())
                if (spot.format.checked) {
                    drawRoundRect(boxColor, box.topLeft, box.size, corner)
                    val w = box.width
                    val h = box.height
                    val stroke = 2.dp.toPx()
                    val a = Offset(box.left + w * 0.24f, box.top + h * 0.52f)
                    val b = Offset(box.left + w * 0.43f, box.top + h * 0.72f)
                    val c = Offset(box.left + w * 0.78f, box.top + h * 0.30f)
                    drawLine(checkColor, a, b, stroke, StrokeCap.Round)
                    drawLine(checkColor, b, c, stroke, StrokeCap.Round)
                } else {
                    val stroke = 2.dp.toPx()
                    val inset = stroke / 2f
                    drawRoundRect(
                        boxColor,
                        Offset(box.left + inset, box.top + inset),
                        Size(box.width - stroke, box.height - stroke),
                        corner,
                        style = Stroke(stroke),
                    )
                }
            }
            spot.format.kind == LineKind.QUOTE -> {
                val first = layout.getLineForOffset(spot.start.coerceAtMost(textLength))
                val last = layout.getLineForOffset(maxOf(spot.start, spot.end - 1).coerceAtMost(textLength))
                val top = layout.getLineTop(first)
                val bottom = layout.getLineBottom(last)
                drawRect(barColor, Offset(2.dp.toPx(), top), Size(QUOTE_BAR_WIDTH.toPx(), bottom - top))
            }
        }
    }
}
