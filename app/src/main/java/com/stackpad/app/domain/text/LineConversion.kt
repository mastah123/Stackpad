package com.stackpad.app.domain.text

import com.stackpad.app.data.model.LineFormat
import com.stackpad.app.data.model.LineKind
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.data.model.QuoteBlock
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextSpan

/** Turns the older list and quote blocks into lines of a text block. */
object LineConversion {
    fun lineKind(kind: ListKind): LineKind = when (kind) {
        ListKind.BULLET -> LineKind.BULLET
        ListKind.NUMBERED -> LineKind.NUMBERED
        ListKind.LETTERED -> LineKind.LETTERED
        ListKind.BULLET_HOLLOW -> LineKind.BULLET_HOLLOW
        ListKind.BULLET_SQUARE -> LineKind.BULLET_SQUARE
        ListKind.UPPER_ALPHA -> LineKind.UPPER_ALPHA
        ListKind.UPPER_ROMAN -> LineKind.UPPER_ROMAN
        ListKind.LOWER_ROMAN -> LineKind.LOWER_ROMAN
        ListKind.GREEK -> LineKind.GREEK
        ListKind.CHECKBOX -> LineKind.TASK
    }

    /** One line per item, each with the list's marker style, its level and (for tick boxes) its tick. Item formatting moves along. */
    fun fromList(block: ListBlock): TextBlock {
        val kind = lineKind(block.kind)
        val text = StringBuilder()
        val spans = ArrayList<TextSpan>()
        val lines = ArrayList<LineFormat>()
        block.items.forEachIndexed { index, item ->
            if (index > 0) text.append('\n')
            val offset = text.length
            text.append(item.text.replace('\n', ' '))
            item.spans.forEach { spans += it.copy(start = it.start + offset, end = it.end + offset) }
            lines += LineFormat(kind, item.indent, checked = kind == LineKind.TASK && item.checked)
        }
        return TextBlock(id = block.id, text = text.toString(), spans = spans, lines = LineFormats.compact(lines))
    }

    /** Every line of the quote is a quote line. */
    fun fromQuote(block: QuoteBlock): TextBlock {
        val count = LineFormats.lineCount(block.text)
        return TextBlock(id = block.id, text = block.text, lines = List(count) { LineFormat(LineKind.QUOTE) })
    }
}
