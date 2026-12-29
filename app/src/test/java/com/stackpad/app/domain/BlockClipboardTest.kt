package com.stackpad.app.domain

import com.stackpad.app.data.model.ChecklistBlock
import com.stackpad.app.data.model.ChecklistItem
import com.stackpad.app.data.model.ImageBlock
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.blocks.BlockClipboard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockClipboardTest {
    @After fun clear() = BlockClipboard.forget()

    @Test fun pastingTheCopiedMarkdownBringsBackTheBlocksWithNewIds() {
        val text = TextBlock("t", text = "red word", spans = listOf(TextSpan(0, 3, SpanType.COLOR_1)))
        val list = ListBlock("l", ListKind.BULLET, listOf(ListItem("i1", "a"), ListItem("i2", "b", indent = 1)))
        val checklist = ChecklistBlock("c", items = listOf(ChecklistItem("k1", "do", dueDate = "2026-12-30")))
        BlockClipboard.remember("md", listOf(text, list, checklist))

        val pasted = BlockClipboard.blocksFor("  md\n")!!
        assertEquals(3, pasted.size)
        val pastedText = pasted[0] as TextBlock
        assertEquals(text.spans, pastedText.spans)
        assertNotEquals(text.id, pastedText.id)
        val pastedList = pasted[1] as ListBlock
        assertEquals(listOf(0, 1), pastedList.items.map { it.indent })
        assertNotEquals(list.items.map { it.id }, pastedList.items.map { it.id })
        val pastedChecklist = pasted[2] as ChecklistBlock
        assertEquals("2026-12-30", pastedChecklist.items.single().dueDate)
        assertNotEquals("k1", pastedChecklist.items.single().id)
    }

    @Test fun otherTextIsNotTreatedAsACopy() {
        BlockClipboard.remember("md", listOf(TextBlock("t", text = "x")))
        assertNull(BlockClipboard.blocksFor("something else"))
    }

    @Test fun pictureBlocksStayMarkdownOnly() {
        BlockClipboard.remember("md", listOf(TextBlock("t", text = "x"), ImageBlock("i", "a.jpg")))
        assertNull(BlockClipboard.blocksFor("md"))
    }

    @Test fun nothingRememberedMeansNothingPasted() = assertNull(BlockClipboard.blocksFor("md"))
}
