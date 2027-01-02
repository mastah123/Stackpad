package com.stackpad.app.domain.text

import com.stackpad.app.data.model.LineFormat

/**
 * What Enter and Backspace do on list, task and quote lines, like in a word processor: Enter on an empty line
 * ends the list (first one level up when it is nested), and Backspace at the start of a line takes the bullet,
 * tick box or quote bar away (first one level up) and keeps the text where it is. The next Backspace then joins the line with the
 * one above, as it does for any line.
 */
object ListTyping {
    /** The text and formats to show instead of what was typed, and where the caret goes. */
    data class Outcome(val text: String, val lines: List<LineFormat>, val caret: Int)

    /**
     * [newText] is what the keyboard made of [oldText]; [caret] is the caret after it. Returns an [Outcome]
     * when the edit is one of the list actions above (and must not be applied as typed), otherwise null.
     */
    fun interpret(oldText: String, lines: List<LineFormat>, newText: String, caret: Int): Outcome? {
        if (lines.isEmpty()) return null
        val all = LineFormats.padded(lines, oldText)

        // Enter typed on an empty list line.
        if (newText.length == oldText.length + 1) {
            val at = caret - 1
            if (at in 0..oldText.length && newText[at] == '\n' && newText.removeRange(at, at + 1) == oldText) {
                val index = LineFormats.lineCount(oldText.substring(0, at)) - 1
                val format = all.getOrNull(index)
                if (format != null && LineFormats.isFormatted(format.kind) && lineText(oldText, index).isEmpty()) {
                    return Outcome(oldText, LineFormats.replaceLine(lines, oldText, index, stepOut(format)), at)
                }
            }
        }

        // Backspace typed at the start of a list line: the line break before it is not removed.
        if (newText.length == oldText.length - 1 && caret in 0 until oldText.length) {
            if (oldText[caret] == '\n' && oldText.removeRange(caret, caret + 1) == newText) {
                val index = LineFormats.lineCount(oldText.substring(0, caret))
                val format = all.getOrNull(index)
                if (format != null && LineFormats.isFormatted(format.kind)) {
                    return Outcome(oldText, LineFormats.replaceLine(lines, oldText, index, stepOut(format)), caret + 1)
                }
            }
        }
        return null
    }

    /** One level up, or a normal paragraph when already on the top level. */
    fun stepOut(format: LineFormat): LineFormat =
        if (format.indent > 0) format.copy(indent = format.indent - 1) else LineFormats.PLAIN

    private fun lineText(text: String, index: Int): String = text.split('\n').getOrElse(index) { "" }
}
