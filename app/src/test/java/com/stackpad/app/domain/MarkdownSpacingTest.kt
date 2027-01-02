package com.stackpad.app.domain

import com.stackpad.app.data.model.LineKind
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.export.ExportFormat
import com.stackpad.app.domain.export.NoteExporter
import com.stackpad.app.domain.text.MarkdownPaste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownSpacingTest {
    private fun text(markdown: String) = MarkdownPaste.blocks(markdown).single() as TextBlock

    private fun export(vararg blocks: com.stackpad.app.data.model.Block) =
        NoteExporter.export(Note("n", "", blocks.toList(), false, 0, 0), ExportFormat.MARKDOWN)

    @Test fun blankLineBetweenParagraphsIsKept() = assertEquals("one\n\ntwo", text("one\n\ntwo").text)

    @Test fun lineBreaksInsideAParagraphStay() = assertEquals("a\nb", text("a\nb").text)

    @Test fun severalBlankLinesBecomeOne() = assertEquals("a\n\nb", text("a\n\n\n\nb").text)

    @Test fun hardBreakSpacesAreDropped() = assertEquals("a\nb", text("a  \nb").text)

    @Test fun headingsDoNotGetBlankLines() {
        val block = text("# Title\n\nbody\n\n## Next\n\nmore")
        assertEquals("Title\nbody\nNext\nmore", block.text)
        assertTrue(block.spans.any { it.type == SpanType.H1 })
        assertTrue(block.spans.any { it.type == SpanType.H2 })
    }

    @Test fun listsDoNotGetBlankLinesAroundThem() {
        // The list is part of the text: no empty line before it or after it.
        val block = MarkdownPaste.blocks("intro\n\n- x\n- y\n\noutro").single() as TextBlock
        assertEquals("intro\nx\ny\noutro", block.text)
        assertEquals(
            listOf(LineKind.PARAGRAPH, LineKind.BULLET, LineKind.BULLET, LineKind.PARAGRAPH),
            block.lines.map { it.kind },
        )
    }

    @Test fun emptyLineOfTheNoteIsWrittenAsBlankLine() {
        assertEquals("a  \nb\n\nc", export(TextBlock("t", text = "a\nb\n\nc")))
    }

    @Test fun headingStaysApartFromItsLines() {
        val block = TextBlock("t", text = "Title\nbody\nmore", spans = listOf(TextSpan(0, 5, SpanType.H2)))
        assertEquals("## Title\n\nbody  \nmore", export(block))
    }

    @Test fun exportAndImportGiveTheSameText() {
        val original = TextBlock("t", text = "first\nsecond\n\nthird\n\n\nfourth")
        val back = text(export(original))
        // Several empty lines come back as one.
        assertEquals("first\nsecond\n\nthird\n\nfourth", back.text)
    }

    @Test fun trailingAndLeadingEmptyLinesAreNotWritten() =
        assertEquals("a", export(TextBlock("t", text = "\n\na\n\n")))
}
