package com.stackpad.app.domain

import com.stackpad.app.data.model.SpanType
import com.stackpad.app.domain.importing.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownInlineTest {
    private val d = "$"

    @Test fun tripleStarsAreBoldItalicWithoutLeftoverStars() {
        val styled = MarkdownParser.inline("***both***")
        assertEquals("both", styled.text)
        val types = styled.spans.map { it.type }.toSet()
        assertTrue(SpanType.BOLD in types && SpanType.ITALIC in types)
    }

    @Test fun escapedDollarLosesItsBackslash() {
        assertEquals("${d}100 is a dollar sign", MarkdownParser.inline("\\${d}100 is a dollar sign").text)
    }

    @Test fun escapedStarsStayLiteral() {
        assertEquals("*not italic*", MarkdownParser.inline("\\*not italic\\*").text)
    }
}
