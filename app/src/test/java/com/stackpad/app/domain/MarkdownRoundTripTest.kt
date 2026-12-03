package com.stackpad.app.domain

import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.export.ExportFormat
import com.stackpad.app.domain.export.NoteExporter
import com.stackpad.app.domain.importing.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRoundTripTest {
    private fun note(vararg blocks: com.stackpad.app.data.model.Block) =
        Note(id = "n", title = "", blocks = blocks.toList(), pinned = false, createdAt = 0, updatedAt = 0)

    private fun md(vararg blocks: com.stackpad.app.data.model.Block) = NoteExporter.export(note(*blocks), ExportFormat.MARKDOWN)

    @Test fun boldItalicUnderlineAndStrikeAreWritten() {
        val text = TextBlock("t", text = "a bold b italic c under d gone", spans = listOf(
            TextSpan(2, 6, SpanType.BOLD), TextSpan(9, 15, SpanType.ITALIC),
            TextSpan(18, 23, SpanType.UNDERLINE), TextSpan(26, 30, SpanType.STRIKE),
        ))
        assertEquals("a **bold** b *italic* c <u>under</u> d ~~gone~~", md(text))
    }

    @Test fun boldAndItalicTogetherUseBothMarks() {
        val text = TextBlock("t", text = "both", spans = listOf(TextSpan(0, 4, SpanType.BOLD), TextSpan(0, 4, SpanType.ITALIC)))
        assertEquals("***both***", md(text))
    }

    @Test fun headingLinesGetHashes() {
        val text = TextBlock("t", text = "Title\nbody", spans = listOf(TextSpan(0, 5, SpanType.H2)))
        assertEquals("## Title\n\nbody", md(text))
    }

    @Test fun roundTripKeepsEveryStyle() {
        val text = TextBlock("t", text = "a bold b italic c gone d", spans = listOf(
            TextSpan(2, 6, SpanType.BOLD), TextSpan(9, 15, SpanType.ITALIC), TextSpan(18, 22, SpanType.STRIKE),
        ))
        val back = MarkdownParser.parse(md(text)).blocks.single() as TextBlock
        assertEquals(text.text, back.text)
        assertEquals(text.spans.toSet(), back.spans.toSet())
    }

    @Test fun specialCharactersSurviveTheRoundTrip() {
        val text = TextBlock("t", text = "5 * 3 and a_b and ~x~ and snake_case")
        val back = MarkdownParser.parse(md(text)).blocks.single() as TextBlock
        assertEquals(text.text, back.text)
        assertEquals(emptyList<TextSpan>(), back.spans)
    }

    @Test fun nestedListsAreIndentedAndRead() {
        val list = ListBlock("l", ListKind.NUMBERED, listOf(
            ListItem("1", "one"), ListItem("2", "sub a", indent = 1), ListItem("3", "sub b", indent = 1), ListItem("4", "two"),
        ))
        val text = md(list)
        assertEquals("1. one\n    1. sub a\n    2. sub b\n2. two", text)
        val back = MarkdownParser.parse(text).blocks.single() as ListBlock
        assertEquals(listOf(0, 1, 1, 0), back.items.map { it.indent })
        assertEquals(listOf("one", "sub a", "sub b", "two"), back.items.map { it.text })
    }

    @Test fun nestedBulletsWithTwoSpaceIndentAreRead() {
        val back = MarkdownParser.parse("- a\n  - b\n    - c\n- d").blocks.single() as ListBlock
        assertEquals(listOf(0, 1, 2, 0), back.items.map { it.indent })
    }

    @Test fun mathIsReadAsSymbols() {
        val back = MarkdownParser.parse("Area is \$\\pi r^2\$ and \\(\\alpha \\leq \\beta\\)").blocks.single() as TextBlock
        assertEquals("Area is πr² and α ≤ β", back.text)
    }

    @Test fun strikeThroughIsReadFromMarkdown() {
        val back = MarkdownParser.parse("keep ~~drop~~ keep").blocks.single() as TextBlock
        assertEquals("keep drop keep", back.text)
        assertTrue(TextSpan(5, 9, SpanType.STRIKE) in back.spans)
    }
}
