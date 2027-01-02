package com.stackpad.app.domain

import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.export.ExportFormat
import com.stackpad.app.domain.export.NoteExporter
import com.stackpad.app.domain.importing.MarkdownParser
import com.stackpad.app.domain.text.ListSpans
import org.junit.Assert.assertEquals
import org.junit.Test

class ListFormattingTest {
    private fun list(markdown: String) = MarkdownParser.parse(markdown, asNote = false).blocks.single() as ListBlock

    private fun export(block: ListBlock) =
        NoteExporter.export(Note("n", "", listOf(block), false, 0, 0), ExportFormat.MARKDOWN)

    @Test fun headingInABulletItem() {
        val items = list("- ## Title\n- plain").items
        assertEquals("Title", items[0].text)
        assertEquals(listOf(TextSpan(0, 5, SpanType.H2)), items[0].spans)
        assertEquals(emptyList<TextSpan>(), items[1].spans)
    }

    @Test fun headingLevelsInNumberedAndDeepItems() {
        val numbered = list("1. # Big\n2. ### Small").items
        assertEquals(SpanType.H1, numbered[0].spans.single().type)
        assertEquals(SpanType.H3, numbered[1].spans.single().type)
        assertEquals(SpanType.H3, list("- ##### Deep").items.single().spans.single().type)
    }

    @Test fun boldAndItalicStayInItems() {
        val item = list("- **bold** and *it*").items.single()
        assertEquals("bold and it", item.text)
        assertEquals(listOf(TextSpan(0, 4, SpanType.BOLD), TextSpan(9, 11, SpanType.ITALIC)), item.spans)
    }

    @Test fun headingWithBoldInside() {
        val item = list("- # A **b**").items.single()
        assertEquals("A b", item.text)
        assertEquals(setOf(SpanType.BOLD, SpanType.H1), item.spans.map { it.type }.toSet())
    }

    @Test fun nestedItemsKeepTheirFormatting() {
        val items = list("- one\n    - ## two").items
        assertEquals(1, items[1].indent)
        assertEquals(SpanType.H2, items[1].spans.single().type)
    }

    @Test fun exportWritesTheFormattingBack() {
        val block = ListBlock(
            "l", ListKind.BULLET,
            listOf(
                ListItem("a", "Title", spans = listOf(TextSpan(0, 5, SpanType.H2))),
                ListItem("b", "bold rest", spans = listOf(TextSpan(0, 4, SpanType.BOLD))),
                ListItem("c", "plain"),
            ),
        )
        assertEquals("- ## Title\n- **bold** rest\n- plain", export(block))
    }

    @Test fun exportAndImportGiveTheSameItems() {
        val block = ListBlock(
            "l", ListKind.NUMBERED,
            listOf(ListItem("a", "Big", spans = listOf(TextSpan(0, 3, SpanType.H1))), ListItem("b", "x", indent = 1)),
        )
        val back = list(export(block))
        assertEquals(block.items.map { it.text }, back.items.map { it.text })
        assertEquals(block.items.map { it.spans }, back.items.map { it.spans })
        assertEquals(block.items.map { it.indent }, back.items.map { it.indent })
    }

    @Test fun splittingAnItemSplitsItsFormatting() {
        val spans = listOf(TextSpan(0, 6, SpanType.H2), TextSpan(4, 6, SpanType.BOLD))
        val (head, tail) = ListSpans.split("abcdef", spans, "abcd", "ef")
        assertEquals(listOf(TextSpan(0, 4, SpanType.H2)), head)
        assertEquals(listOf(TextSpan(0, 2, SpanType.H2), TextSpan(0, 2, SpanType.BOLD)), tail)
    }

    @Test fun splittingWithChangedTextDropsTheFormatting() {
        val (head, tail) = ListSpans.split("abc", listOf(TextSpan(0, 3, SpanType.BOLD)), "a", "xyz")
        assertEquals(emptyList<TextSpan>(), head)
        assertEquals(emptyList<TextSpan>(), tail)
    }
}
