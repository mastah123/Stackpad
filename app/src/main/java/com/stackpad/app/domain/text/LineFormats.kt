package com.stackpad.app.domain.text

import com.stackpad.app.data.model.LineFormat
import com.stackpad.app.data.model.LineKind

/**
 * Keeps the per-line formats of a text block ([com.stackpad.app.data.model.TextBlock.lines]) in step with its text,
 * the way [SpanEditing] does for letter spans. An empty list always means "every line is a normal paragraph".
 */
object LineFormats {
    val PLAIN = LineFormat()
    const val MAX_INDENT = 4

    /** A bullet, number or letter line (not a normal paragraph, task or quote). */
    fun isList(kind: LineKind): Boolean = kind != LineKind.PARAGRAPH && kind != LineKind.TASK && kind != LineKind.QUOTE

    /** Lines that go in levels: list lines and tasks. */
    fun isIndentable(kind: LineKind): Boolean = isList(kind) || kind == LineKind.TASK

    /** Any line that is more than a normal paragraph: Enter on it when empty and Backspace at its start undo it. */
    fun isFormatted(kind: LineKind): Boolean = kind != LineKind.PARAGRAPH

    fun replaceLine(lines: List<LineFormat>, text: String, index: Int, format: LineFormat): List<LineFormat> =
        compact(padded(lines, text).toMutableList().also { it[index] = format })

    /**
     * Moves the list and task lines touched by `[start, end]` one level by [delta] (a line can go at most one level
     * deeper than the list line above it). Null when nothing changes.
     */
    fun changeIndent(lines: List<LineFormat>, text: String, start: Int, end: Int, delta: Int): List<LineFormat>? {
        if (lines.isEmpty()) return null
        val all = padded(lines, text).toMutableList()
        val first = lineCount(text.substring(0, start.coerceIn(0, text.length))) - 1
        val last = lineCount(text.substring(0, end.coerceIn(0, text.length))) - 1
        var changed = false
        for (i in first..minOf(last, all.lastIndex)) {
            val format = all[i]
            if (!isIndentable(format.kind)) continue
            val above = all.getOrNull(i - 1)
            val deepest = if (above != null && isIndentable(above.kind)) minOf(MAX_INDENT, above.indent + 1) else 0
            val target = (format.indent + delta).coerceIn(0, deepest)
            if (target != format.indent) {
                all[i] = format.copy(indent = target)
                changed = true
            }
        }
        return if (changed) all else null
    }

    fun lineCount(text: String): Int = text.count { it == '\n' } + 1

    /** One entry per line of [text]: missing lines are normal paragraphs, extra entries are cut. */
    fun padded(lines: List<LineFormat>, text: String): List<LineFormat> {
        val count = lineCount(text)
        return if (lines.size == count) lines else List(count) { lines.getOrElse(it) { PLAIN } }
    }

    /** All normal paragraphs is stored as an empty list. */
    fun compact(lines: List<LineFormat>): List<LineFormat> = if (lines.all { it == PLAIN }) emptyList() else lines

    /** The formats of two texts that are joined with one line break between them. */
    fun join(first: List<LineFormat>, firstText: String, second: List<LineFormat>, secondText: String): List<LineFormat> {
        if (first.isEmpty() && second.isEmpty()) return emptyList()
        return compact(padded(first, firstText) + padded(second, secondText))
    }

    /** The formats of the lines of `text[from, to)`; a line that is only partly inside keeps its format. */
    fun slice(lines: List<LineFormat>, text: String, from: Int, to: Int): List<LineFormat> {
        if (lines.isEmpty()) return emptyList()
        val all = padded(lines, text)
        val first = lineCount(text.substring(0, from)) - 1
        val count = lineCount(text.substring(from, to))
        return compact(all.subList(first, minOf(first + count, all.size)).toList())
    }

    /**
     * The formats after the text changed from [oldText] to [newText] in one place (typing, deleting, pasting):
     * a line break that is typed makes a new line with the format of the line it was typed in (a new task
     * starts unticked and without a date); a line break that is deleted joins the next line into this one.
     *
     * The texts alone cannot tell where an Enter was typed when the line breaks next to each other (the end
     * of one line or the start of the next give the same text), so pass the [caret] after the edit when you
     * have it.
     */
    fun adjust(lines: List<LineFormat>, oldText: String, newText: String, caret: Int? = null): List<LineFormat> {
        if (lines.isEmpty() || oldText == newText) return lines
        val max = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < max && oldText[prefix] == newText[prefix]) prefix++
        var suffix = 0
        while (suffix < max - prefix && oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]) suffix++
        val removedLength = oldText.length - prefix - suffix
        val insertedLength = newText.length - prefix - suffix

        // With the caret, a pure insertion or deletion is placed exactly where it happened.
        if (caret != null) {
            if (removedLength == 0 && insertedLength > 0) {
                val start = caret - insertedLength
                if (start in 0..oldText.length && newText.removeRange(start, caret) == oldText) prefix = start
            } else if (insertedLength == 0 && removedLength > 0) {
                if (caret in 0..newText.length && oldText.removeRange(caret, caret + removedLength) == newText) prefix = caret
            }
        }

        val removedBreaks = oldText.substring(prefix, prefix + removedLength).count { it == '\n' }
        val insertedBreaks = newText.substring(prefix, prefix + insertedLength).count { it == '\n' }
        if (removedBreaks == 0 && insertedBreaks == 0) return lines

        val result = padded(lines, oldText).toMutableList()
        val at = lineCount(oldText.substring(0, prefix)) - 1
        repeat(removedBreaks) { if (at + 1 < result.size) result.removeAt(at + 1) }
        val inherited = result.getOrElse(at) { PLAIN }.let {
            if (it.kind == LineKind.TASK) it.copy(checked = false, dueDate = null) else it
        }
        repeat(insertedBreaks) { result.add(at + 1, inherited) }
        return compact(padded(result, newText))
    }
}
