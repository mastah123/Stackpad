package com.stackpad.app.domain

import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.data.model.QuoteBlock
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.domain.text.MarkdownPaste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownPasteTest {
    @Test fun recognisesBlockMarkdown() {
        assertTrue(MarkdownPaste.looksLikeBlocks("Intro\n- one\n- two"))
        assertTrue(MarkdownPaste.looksLikeBlocks("> quote\nmore"))
        assertFalse(MarkdownPaste.looksLikeBlocks("just\nsome\nlines"))
        assertFalse(MarkdownPaste.looksLikeBlocks("- single line"))
    }

    @Test fun onlyAPureInsertionCounts() {
        assertEquals(2 to "- a\n- b", MarkdownPaste.pastedPiece("xy", "xy- a\n- b"))
        assertNull(MarkdownPaste.pastedPiece("hello", "help"))
        assertNull(MarkdownPaste.pastedPiece("ab", "aqb"))
    }

    @Test fun pastedMarkdownBecomesBlocks() {
        val blocks = MarkdownPaste.blocks("# Title\nSome **bold** text\n\n- one\n- two\n\n> quoted")
        assertEquals(3, blocks.size)
        val text = blocks[0] as TextBlock
        assertEquals("Title\nSome bold text", text.text)
        assertTrue(TextSpan(0, 5, SpanType.H1) in text.spans)
        assertTrue(TextSpan(11, 15, SpanType.BOLD) in text.spans)
        assertEquals(ListKind.BULLET, (blocks[1] as ListBlock).kind)
        assertTrue(blocks[2] is QuoteBlock)
    }
}
