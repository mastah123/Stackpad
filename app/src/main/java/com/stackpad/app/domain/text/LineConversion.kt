package com.stackpad.app.domain.text

import com.stackpad.app.data.model.Block
import com.stackpad.app.data.model.LineFormat
import com.stackpad.app.data.model.LineKind
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListItem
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

    /** The list marker style of a line kind, or null for paragraphs and quotes. */
    fun listKind(kind: LineKind): ListKind? = when (kind) {
        LineKind.BULLET -> ListKind.BULLET
        LineKind.NUMBERED -> ListKind.NUMBERED
        LineKind.LETTERED -> ListKind.LETTERED
        LineKind.BULLET_HOLLOW -> ListKind.BULLET_HOLLOW
        LineKind.BULLET_SQUARE -> ListKind.BULLET_SQUARE
        LineKind.UPPER_ALPHA -> ListKind.UPPER_ALPHA
        LineKind.UPPER_ROMAN -> ListKind.UPPER_ROMAN
        LineKind.LOWER_ROMAN -> ListKind.LOWER_ROMAN
        LineKind.GREEK -> ListKind.GREEK
        LineKind.TASK -> ListKind.CHECKBOX
        LineKind.PARAGRAPH, LineKind.QUOTE -> null
    }

    /**
     * The older block shapes for a text block with line formats: a list block for each run of the same kind of list
     * line, a quote block for quote lines, a text block for the other lines. Exports, previews and PDF/image
     * export read notes this way, so they show lists the way they always did.
     */
    fun toLegacy(block: TextBlock): List<Block> {
        if (block.lines.isEmpty()) return listOf(block)
        val formats = LineFormats.padded(block.lines, block.text)
        if (formats.all { it.kind == LineKind.PARAGRAPH }) return listOf(block.copy(lines = emptyList()))
        val rows = block.text.split('\n')
        val starts = IntArray(rows.size)
        for (i in 1 until rows.size) starts[i] = starts[i - 1] + rows[i - 1].length + 1

        val out = ArrayList<Block>()
        var index = 0
        var piece = 0
        fun nextId(): String = if (piece++ == 0) block.id else "${block.id}:${piece - 1}"
        while (index < rows.size) {
            val kind = formats[index].kind
            var end = index
            while (end + 1 < rows.size && formats[end + 1].kind == kind) end++
            val from = starts[index]
            val to = starts[end] + rows[end].length
            when {
                kind == LineKind.PARAGRAPH -> out += TextBlock(
                    id = nextId(),
                    text = block.text.substring(from, to),
                    spans = clip(block.spans, from, to, from),
                    size = block.size,
                )
                kind == LineKind.QUOTE -> out += QuoteBlock(id = nextId(), text = block.text.substring(from, to))
                else -> {
                    var above = -1
                    val items = (index..end).map { line ->
                        val indent = minOf(formats[line].indent, above + 1)
                        above = indent
                        ListItem(
                            id = "${block.id}:${line}",
                            text = rows[line],
                            checked = formats[line].checked,
                            indent = indent,
                            spans = clip(block.spans, starts[line], starts[line] + rows[line].length, starts[line]),
                        )
                    }
                    out += ListBlock(id = nextId(), kind = listKind(kind) ?: ListKind.BULLET, items = items)
                }
            }
            index = end + 1
        }
        return out
    }

    /** [blocks] with every text block that has line formats turned back into list, quote and text blocks. */
    fun legacyBlocks(blocks: List<Block>): List<Block> = blocks.flatMap { if (it is TextBlock) toLegacy(it) else listOf(it) }

    /** The spans inside `[from, to)`, moved so that [origin] becomes 0. */
    private fun clip(spans: List<TextSpan>, from: Int, to: Int, origin: Int): List<TextSpan> = spans.mapNotNull { span ->
        val start = maxOf(span.start, from)
        val end = minOf(span.end, to)
        if (end > start) span.copy(start = start - origin, end = end - origin) else null
    }
}
