package com.stackpad.app.domain

import com.stackpad.app.data.model.LineFormat
import com.stackpad.app.data.model.LineKind
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.data.model.QuoteBlock
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.export.ExportFormat
import com.stackpad.app.domain.export.NoteExporter
import com.stackpad.app.data.model.Note
import com.stackpad.app.domain.text.LineConversion
import com.stackpad.app.domain.text.LineFormats
import com.stackpad.app.domain.text.ListMarkers
import com.stackpad.app.domain.text.ListTyping
import com.stackpad.app.domain.text.TextRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListLinesTest {
    private val bullet = LineFormat(LineKind.BULLET)
    private val sub = LineFormat(LineKind.BULLET, indent = 1)
    private val numbered = LineFormat(LineKind.NUMBERED)
    private val plain = LineFormat()
    private val quote = LineFormat(LineKind.QUOTE)

    // ---- Enter and Backspace on list lines

    @Test fun enterOnAnEmptyBulletEndsTheList() {
        val outcome = ListTyping.interpret("one\n", listOf(bullet, bullet), "one\n\n", caret = 5)!!
        assertEquals("one\n", outcome.text)
        assertEquals(listOf(bullet, plain), outcome.lines)
        assertEquals(4, outcome.caret)
    }

    @Test fun enterOnAnEmptyNestedBulletGoesUpOneLevel() {
        val outcome = ListTyping.interpret("a\n", listOf(bullet, sub), "a\n\n", caret = 3)!!
        assertEquals(listOf(bullet, bullet), outcome.lines)
    }

    @Test fun enterOnALineWithTextContinuesTheList() =
        assertNull(ListTyping.interpret("one", listOf(bullet), "one\n", caret = 4))

    @Test fun enterOnAnEmptyFirstLineOfABlock() {
        val outcome = ListTyping.interpret("", listOf(bullet), "\n", caret = 1)!!
        assertEquals("", outcome.text)
        assertEquals(emptyList<LineFormat>(), outcome.lines)
        assertEquals(0, outcome.caret)
    }

    @Test fun backspaceAtTheStartOfABulletLineKeepsTheWordAndDropsTheBullet() {
        // "one\ntwo": Backspace at the start of "two" would remove the line break at index 3.
        val outcome = ListTyping.interpret("one\ntwo", listOf(bullet, bullet), "onetwo", caret = 3)!!
        assertEquals("one\ntwo", outcome.text)
        assertEquals(listOf(bullet, plain), outcome.lines)
        assertEquals(4, outcome.caret)
    }

    @Test fun backspaceAtTheStartOfANestedLineGoesUpOneLevel() {
        val outcome = ListTyping.interpret("one\ntwo", listOf(bullet, sub), "onetwo", caret = 3)!!
        assertEquals(listOf(bullet, bullet), outcome.lines)
    }

    @Test fun backspaceAtTheStartOfAPlainLineJoinsItWithTheLineAbove() =
        assertNull(ListTyping.interpret("one\ntwo", listOf(bullet, plain), "onetwo", caret = 3))

    @Test fun backspaceInsideAListLineIsJustTyping() =
        assertNull(ListTyping.interpret("one\ntwo", listOf(bullet, bullet), "one\ntw", caret = 6))

    @Test fun noListLinesMeansNoSpecialBehaviour() =
        assertNull(ListTyping.interpret("a\n", emptyList(), "a\n\n", caret = 3))

    // ---- Tab

    @Test fun indentGoesOneLevelBelowTheLineAbove() {
        val text = "a\nb\nc"
        val flat = listOf(bullet, bullet, bullet)
        assertEquals(listOf(bullet, sub, bullet), LineFormats.changeIndent(flat, text, 2, 2, 1))
        // The first line has nothing above it to go under, and the top level cannot go further out.
        assertNull(LineFormats.changeIndent(flat, text, 0, 0, 1))
        assertNull(LineFormats.changeIndent(flat, text, 0, 0, -1))
        assertEquals(flat, LineFormats.changeIndent(listOf(bullet, sub, bullet), text, 2, 2, -1))
    }

    @Test fun indentAppliesToEveryListLineOfTheSelection() {
        val lines = listOf(bullet, bullet, bullet, plain)
        // The selection covers "b" and "c"; "d" is not a list line.
        assertEquals(listOf(bullet, sub, sub, plain), LineFormats.changeIndent(lines, "a\nb\nc\nd", 2, 5, 1))
    }

    // ---- Markers

    @Test fun numbersGoOnAndRestartAfterAParagraph() {
        val lines = listOf(numbered, numbered, plain, numbered)
        assertEquals(listOf("1.", "2.", null, "1."), ListMarkers.forLines("a\nb\nc\nd", lines))
    }

    @Test fun nestedNumbersCountPerLevel() {
        val lines = listOf(numbered, LineFormat(LineKind.NUMBERED, 1), LineFormat(LineKind.NUMBERED, 1), numbered, LineFormat(LineKind.NUMBERED, 1))
        assertEquals(listOf("1.", "1.", "2.", "2.", "1."), ListMarkers.forLines("a\nb\nc\nd\ne", lines))
    }

    @Test fun bulletsAndAnotherKindStartOver() {
        val lines = listOf(numbered, bullet, numbered)
        assertEquals(listOf("1.", "•", "1."), ListMarkers.forLines("a\nb\nc", lines))
    }

    @Test fun noFormatsNoMarkers() = assertEquals(emptyList<String?>(), ListMarkers.forLines("a\nb", emptyList()))

    // ---- Lists are lines, and back again for exports

    @Test fun normalizingTurnsABulletListIntoLinesOfTheTextAround() {
        val blocks = listOf(
            TextBlock("t1", text = "intro"),
            ListBlock("l", ListKind.BULLET, listOf(ListItem("1", "x"), ListItem("2", "y", indent = 1))),
            TextBlock("t2", text = "outro"),
        )
        val merged = TextRuns.normalize(blocks).blocks.single() as TextBlock
        assertEquals("intro\nx\ny\noutro", merged.text)
        assertEquals(listOf(plain, bullet, sub, plain), merged.lines)
    }

    @Test fun tickBoxListsBecomeTaskLines() {
        val list = ListBlock("l", ListKind.CHECKBOX, listOf(ListItem("1", "x", checked = true), ListItem("2", "y")))
        val block = TextRuns.normalize(listOf(list)).blocks.single() as TextBlock
        assertEquals("x\ny", block.text)
        assertEquals(listOf(LineFormat(LineKind.TASK, checked = true), LineFormat(LineKind.TASK)), block.lines)
    }

    @Test fun quotesBecomeQuoteLinesInTheTextAround() {
        val blocks = listOf(TextBlock("a", text = "before"), QuoteBlock("q", "wise\nwords"), TextBlock("b", text = "after"))
        val block = TextRuns.normalize(blocks).blocks.single() as TextBlock
        assertEquals("before\nwise\nwords\nafter", block.text)
        assertEquals(listOf(plain, quote, quote, plain), block.lines)
    }

    @Test fun theTaskListWithDueDatesStaysABlock() {
        val list = com.stackpad.app.data.model.ChecklistBlock("c", items = listOf(com.stackpad.app.data.model.ChecklistItem("1", "x", dueDate = "2026-12-30")))
        assertEquals(listOf(list), TextRuns.normalize(listOf(list)).blocks)
    }

    @Test fun tasksGoBackToATickBoxListForExport() {
        val block = TextBlock("t", text = "a\nb", lines = listOf(LineFormat(LineKind.TASK, checked = true), LineFormat(LineKind.TASK)))
        val list = LineConversion.toLegacy(block).single() as ListBlock
        assertEquals(ListKind.CHECKBOX, list.kind)
        assertEquals(listOf(true, false), list.items.map { it.checked })
        val md = NoteExporter.export(Note("n", "", listOf(block), false, 0, 0), ExportFormat.MARKDOWN)
        assertEquals("- [x] a\n- [ ] b", md)
    }

    @Test fun listsAndQuotesNeedNoEmptyTextBlockAfterThem() {
        assertTrue(TextRuns.becomesText(TextBlock("t")))
        assertTrue(TextRuns.becomesText(ListBlock("l", ListKind.BULLET, listOf(ListItem("1")))))
        assertTrue(TextRuns.becomesText(QuoteBlock("q")))
        assertTrue(!TextRuns.becomesText(com.stackpad.app.data.model.DividerBlock("d")))
        // A new list in an empty note is one empty list line, with the caret on it.
        val block = TextRuns.normalize(listOf(ListBlock("l", ListKind.BULLET, listOf(ListItem("1"))))).blocks.single() as TextBlock
        assertEquals("", block.text)
        assertEquals(listOf(bullet), block.lines)
    }

    // ---- Tasks and quotes follow the same Enter / Backspace / Tab rules

    @Test fun enterOnAnEmptyTaskEndsTheTasks() {
        val task = LineFormat(LineKind.TASK)
        val outcome = ListTyping.interpret("a\n", listOf(task, task), "a\n\n", caret = 3)!!
        assertEquals(listOf(task, plain), outcome.lines)
    }

    @Test fun backspaceAtTheStartOfAQuoteLineRemovesTheBar() {
        val outcome = ListTyping.interpret("a\nb", listOf(plain, quote), "ab", caret = 1)!!
        assertEquals(emptyList<LineFormat>(), outcome.lines)
        assertEquals("a\nb", outcome.text)
    }

    @Test fun aNewTaskLineIsNotTicked() {
        val done = LineFormat(LineKind.TASK, checked = true)
        assertEquals(listOf(done, LineFormat(LineKind.TASK)), LineFormats.adjust(listOf(done), "a", "a\n", caret = 2))
    }

    @Test fun tasksCanBeIndentButQuotesCannot() {
        val task = LineFormat(LineKind.TASK)
        assertEquals(listOf(task, LineFormat(LineKind.TASK, indent = 1)), LineFormats.changeIndent(listOf(task, task), "a\nb", 2, 2, 1))
        assertNull(LineFormats.changeIndent(listOf(quote, quote), "a\nb", 2, 2, 1))
    }

    @Test fun normalizingTwiceChangesNothing() {
        val once = TextRuns.normalize(listOf(ListBlock("l", ListKind.NUMBERED, listOf(ListItem("1", "x"))))).blocks
        assertEquals(once, TextRuns.normalize(once).blocks)
    }

    @Test fun linesBecomeListBlocksAgainForExport() {
        val block = TextBlock(
            "t", text = "intro\nx\ny\nmore",
            spans = listOf(TextSpan(6, 7, SpanType.BOLD)),
            lines = listOf(plain, bullet, sub, plain),
        )
        val legacy = LineConversion.toLegacy(block)
        assertEquals(3, legacy.size)
        assertEquals("intro", (legacy[0] as TextBlock).text)
        val list = legacy[1] as ListBlock
        assertEquals(ListKind.BULLET, list.kind)
        assertEquals(listOf("x", "y"), list.items.map { it.text })
        assertEquals(listOf(0, 1), list.items.map { it.indent })
        assertEquals(listOf(TextSpan(0, 1, SpanType.BOLD)), list.items[0].spans)
        assertEquals("more", (legacy[2] as TextBlock).text)
    }

    @Test fun differentKindsOfListsAreSeparateBlocks() {
        val block = TextBlock("t", text = "a\nb", lines = listOf(bullet, numbered))
        val legacy = LineConversion.toLegacy(block)
        assertEquals(listOf(ListKind.BULLET, ListKind.NUMBERED), legacy.map { (it as ListBlock).kind })
    }

    @Test fun quoteLinesBecomeAQuoteBlock() {
        val block = TextBlock("t", text = "a\nb", lines = List(2) { LineFormat(LineKind.QUOTE) })
        assertEquals("a\nb", (LineConversion.toLegacy(block).single() as QuoteBlock).text)
    }

    @Test fun aTextBlockWithoutListLinesIsLeftAlone() {
        val block = TextBlock("t", text = "a\nb")
        assertEquals(listOf<Any>(block), LineConversion.toLegacy(block))
        assertNotNull(LineConversion.toLegacy(block.copy(lines = listOf(plain, plain))).single())
    }

    @Test fun markdownExportWritesListLinesAsAList() {
        val block = TextBlock("t", text = "intro\nx\ny", lines = listOf(plain, numbered, numbered))
        val md = NoteExporter.export(Note("n", "", listOf(block), false, 0, 0), ExportFormat.MARKDOWN)
        assertEquals("intro\n\n1. x\n2. y", md)
    }

    @Test fun plainTextExportShowsTheMarkers() {
        val block = TextBlock("t", text = "x\ny", lines = listOf(bullet, bullet))
        val text = NoteExporter.export(Note("n", "", listOf(block), false, 0, 0), ExportFormat.PLAIN)
        assertTrue(text.contains("x") && text.contains("y"))
    }
}
