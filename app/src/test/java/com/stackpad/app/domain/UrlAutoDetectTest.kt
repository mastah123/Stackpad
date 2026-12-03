package com.stackpad.app.domain

import com.stackpad.app.domain.text.MathSymbols
import com.stackpad.app.domain.text.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlAutoDetectTest {
    private fun urls(text: String) = UrlUtils.findUrls(text).map { it.url }

    @Test fun bareAddressesAreFound() {
        assertEquals(listOf("github.com/user/repo"), urls("see github.com/user/repo."))
        assertEquals(listOf("youtu.be/abc123"), urls("watch youtu.be/abc123 now"))
        assertEquals(listOf("example.com"), urls("example.com"))
        assertEquals(listOf("docs.example.co.uk/a?b=1"), urls("(docs.example.co.uk/a?b=1)"))
    }

    @Test fun schemeAndWwwStillWork() {
        assertEquals(listOf("https://x.org/a_b", "www.y.com"), urls("https://x.org/a_b and www.y.com,"))
    }

    @Test fun matchCoversTheAddressOnly() {
        val match = UrlUtils.findUrls("go to example.com, ok").single()
        assertEquals("go to ".length, match.start)
        assertEquals("go to example.com".length, match.end)
    }

    @Test fun ordinaryTextIsNotALink() {
        assertEquals(emptyList<String>(), urls("notes.txt and node.js, e.g. report.final or 3.5 or a@b.com"))
        assertEquals(emptyList<String>(), urls("mail me at name@gmail.com"))
    }

    @Test fun symbolReplacesTheSelection() {
        assertEquals("a²c" to 2, MathSymbols.insert("abc", 1, 2, "²"))
        assertEquals("x√" to 2, MathSymbols.insert("x", 1, 1, "√"))
        assertEquals("π" to 1, MathSymbols.insert("", 5, 9, "π"))
    }
}
