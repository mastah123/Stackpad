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
import com.stackpad.app.domain.text.LineConversion
import com.stackpad.app.domain.text.LineFormats
import com.stackpad.app.domain.text.TextRuns
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineFormatsTest {
    private val bullet = LineFormat(LineKind.BULLET)
    private val sub = LineFormat(LineKind.BULLET, indent = 1)
    private val plain = LineFormat()
    private val task = LineFormat(LineKind.TASK, checked = true, dueDate = "2026-12-30")

    @Test fun noFormatsStayNoFormats() {
        assertEquals(emptyList<LineFormat>(), LineFormats.adjust(emptyList(), "a", "a\nb"))
        assertEquals(emptyList<LineFormat>(), LineFormats.compact(listOf(plain, plain)))
    }

    @Test fun typingLettersChangesNothing() =
        assertEquals(listOf(bullet, sub), LineFormats.adjust(listOf(bullet, sub), "ab\ncd", "abX\ncd"))

    @Test fun enterAtTheEndOfALineStartsALineWithTheSameFormat() =
        assertEquals(listOf(bullet, bullet, sub), LineFormats.adjust(listOf(bullet, sub), "ab\ncd", "ab\n\ncd", caret = 3))

    @Test fun enterAtTheStartOfTheNextLineSplitsThatLine() =
        assertEquals(listOf(bullet, sub, sub), LineFormats.adjust(listOf(bullet, sub), "ab\ncd", "ab\n\ncd", caret = 4))

    @Test fun backspaceOnAnEmptyLineRemovesThatLineAndKeepsTheOthers() =
        assertEquals(listOf(bullet, sub), LineFormats.adjust(listOf(bullet, plain, sub), "ab\n\ncd", "ab\ncd", caret = 2))

    @Test fun enterInTheMiddleOfALine() =
        assertEquals(listOf(sub, sub, plain), LineFormats.adjust(listOf(sub, plain), "abcd\nx", "ab\ncd\nx"))

    @Test fun enterAtTheStartOfALineKeepsBothLinesInTheList() =
        assertEquals(listOf(bullet, bullet), LineFormats.adjust(listOf(bullet), "abc", "\nabc"))

    @Test fun deletingALineBreakJoinsTheNextLineIntoThisOne() =
        assertEquals(listOf(bullet, plain), LineFormats.adjust(listOf(bullet, sub, plain), "ab\ncd\nx", "abcd\nx"))

    @Test fun deletingSeveralLinesAtOnce() =
        assertEquals(listOf(bullet), LineFormats.adjust(listOf(bullet, sub, plain), "a\nb\nc", "a"))

    @Test fun pastingSeveralLinesGivesThemTheFormatOfTheLine() =
        assertEquals(listOf(sub, sub, sub), LineFormats.adjust(listOf(sub), "a", "a\nb\nc"))

    @Test fun aNewTaskIsNotTickedAndHasNoDate() {
        val result = LineFormats.adjust(listOf(task), "done", "done\n")
        assertEquals(task, result[0])
        assertEquals(LineFormat(LineKind.TASK), result[1])
    }

    @Test fun joinPadsTheSideWithoutFormats() {
        assertEquals(listOf(plain, plain, bullet), LineFormats.join(emptyList(), "a\nb", listOf(bullet), "c"))
        assertEquals(emptyList<LineFormat>(), LineFormats.join(emptyList(), "a", emptyList(), "b"))
    }

    @Test fun sliceKeepsTheLinesInsideTheRange() {
        val lines = listOf(bullet, sub, plain)
        assertEquals(listOf(sub), LineFormats.slice(lines, "ab\ncd\nef", 3, 5))
        assertEquals(listOf(sub, plain), LineFormats.slice(lines, "ab\ncd\nef", 3, 8))
        assertEquals(emptyList<LineFormat>(), LineFormats.slice(emptyList(), "ab\ncd", 0, 2))
    }

    @Test fun mergingTextBlocksMergesTheirLines() {
        val a = TextBlock("a", text = "one", lines = listOf(bullet))
        val b = TextBlock("b", text = "two\nthree", spans = listOf(TextSpan(0, 3, SpanType.BOLD)))
        val merged = TextRuns.normalize(listOf(a, b)).blocks.single() as TextBlock
        assertEquals("one\ntwo\nthree", merged.text)
        assertEquals(listOf(bullet, plain, plain), merged.lines)
        assertEquals(listOf(TextSpan(4, 7, SpanType.BOLD)), merged.spans)
    }

    @Test fun splittingATextBlockSplitsItsLines() {
        val block = TextBlock("t", text = "aa\nbb\ncc", lines = listOf(bullet, sub, plain))
        val (before, after) = TextRuns.splitAround(block, 3)
        assertEquals("aa", before!!.text)
        assertEquals(listOf(bullet), before.lines)
        assertEquals("bb\ncc", after!!.text)
        assertEquals(listOf(sub, plain), after.lines)
    }

    @Test fun lineBlocksCarryTheirOwnFormat() {
        val block = TextBlock("t", text = "aa\nbb", lines = listOf(bullet, plain))
        val lines = TextRuns.toLineBlocks(block)
        assertEquals(listOf(bullet), lines[0].lines)
        assertEquals(listOf(plain), lines[1].lines)
    }

    @Test fun aListBecomesLines() {
        val list = ListBlock(
            "l", ListKind.CHECKBOX,
            listOf(
                ListItem("1", "buy", checked = true, spans = listOf(TextSpan(0, 3, SpanType.BOLD))),
                ListItem("2", "milk", indent = 1, spans = listOf(TextSpan(0, 4, SpanType.H2))),
            ),
        )
        val block = LineConversion.fromList(list)
        assertEquals("l", block.id)
        assertEquals("buy\nmilk", block.text)
        assertEquals(listOf(TextSpan(0, 3, SpanType.BOLD), TextSpan(4, 8, SpanType.H2)), block.spans)
        assertEquals(listOf(LineFormat(LineKind.TASK, checked = true), LineFormat(LineKind.TASK, indent = 1)), block.lines)
    }

    @Test fun aNumberedListKeepsItsMarkerStyleAndLevels() {
        val list = ListBlock("l", ListKind.UPPER_ROMAN, listOf(ListItem("1", "a"), ListItem("2", "b", indent = 2)))
        assertEquals(
            listOf(LineFormat(LineKind.UPPER_ROMAN), LineFormat(LineKind.UPPER_ROMAN, indent = 2)),
            LineConversion.fromList(list).lines,
        )
    }

    @Test fun aQuoteBecomesQuoteLines() {
        val block = LineConversion.fromQuote(QuoteBlock("q", "one\ntwo"))
        assertEquals("one\ntwo", block.text)
        assertEquals(List(2) { LineFormat(LineKind.QUOTE) }, block.lines)
    }

    @Test fun everyListKindHasALineKind() {
        ListKind.values().forEach { assertTrue(LineConversion.lineKind(it) != LineKind.PARAGRAPH) }
    }

    @Test fun lineFormatsSurviveJson() {
        val json = Json { encodeDefaults = true }
        val serializer = ListSerializer(LineFormat.serializer())
        val lines = listOf(plain, sub, task)
        assertEquals(lines, json.decodeFromString(serializer, json.encodeToString(serializer, lines)))
    }
}
