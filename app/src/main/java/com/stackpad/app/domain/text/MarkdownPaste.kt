package com.stackpad.app.domain.text

import com.stackpad.app.data.model.Block
import com.stackpad.app.domain.importing.MarkdownParser

/** Markdown pasted into a text block (for example from Stackpad's own Copy) becomes real blocks. */
object MarkdownPaste {
    private val blockLine = Regex("""^\s*(?:[-*+]\s|\d+[.)]\s|>\s?|#{1,6}\s|```|~~~|\|.*\|)""")

    /** True for several lines of which at least one starts a list, quote, heading, code fence or table. */
    fun looksLikeBlocks(text: String): Boolean =
        text.contains('\n') && text.lineSequence().any { blockLine.containsMatchIn(it) }

    /**
     * For an edit that only inserted a block-like piece of Markdown: where it went (the offset in the
     * old text) and the piece. Null for ordinary typing or pasting.
     */
    fun pastedPiece(oldText: String, newText: String): Pair<Int, String>? {
        val change = SpanEditing.diff(oldText, newText)
        if (change.removed != 0 || change.inserted < 3) return null
        val piece = newText.substring(change.prefix, change.newEnd)
        return if (looksLikeBlocks(piece)) change.prefix to piece else null
    }

    /** The blocks [markdown] describes (headings as line headings, neighbouring text joined). */
    fun blocks(markdown: String): List<Block> =
        TextRuns.normalize(MarkdownParser.parse(markdown, asNote = false).blocks).blocks
}
