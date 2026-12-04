package com.stackpad.app.domain

import com.stackpad.app.domain.link.HtmlMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlMetaTest {
    @Test fun readsOpenGraphTitleAndImage() {
        val html = """<html><head><title>Fallback</title>
            <meta property="og:title" content="Great &amp; simple">
            <meta property='og:image' content='https://cdn.example.com/a.jpg'></head></html>"""
        val meta = HtmlMeta.parse(html, "https://example.com/post")
        assertEquals("Great & simple", meta.title)
        assertEquals("https://cdn.example.com/a.jpg", meta.imageUrl)
    }

    @Test fun relativeImagesAreMadeAbsolute() {
        val meta = HtmlMeta.parse("""<meta name="twitter:image" content="/img/cover.png">""", "https://example.com/blog/post")
        assertEquals("https://example.com/img/cover.png", meta.imageUrl)
    }

    @Test fun fallsBackToTheTitleTag() {
        val meta = HtmlMeta.parse("<head><title>\n  Hello   world </title></head>", "https://example.com")
        assertEquals("Hello world", meta.title)
        assertNull(meta.imageUrl)
    }

    @Test fun contentBeforePropertyOrderDoesNotMatter() {
        val meta = HtmlMeta.parse("""<meta content="https://x.com/i.webp" property="og:image"/>""", "https://x.com")
        assertEquals("https://x.com/i.webp", meta.imageUrl)
    }

    @Test fun detectsPictureAddresses() {
        assertTrue(HtmlMeta.looksLikeImageUrl("https://x.com/a/photo.JPG?size=large"))
        assertTrue(HtmlMeta.looksLikeImageUrl("https://x.com/p.png#top"))
        assertFalse(HtmlMeta.looksLikeImageUrl("https://x.com/page.html"))
        assertFalse(HtmlMeta.looksLikeImageUrl("https://x.com/"))
    }

    @Test fun nonWebAddressesAreRejected() = assertNull(HtmlMeta.resolve("https://x.com", "javascript:alert(1)"))

    @Test fun readsDescriptionSiteNameAndTouchIcon() {
        val html = """<meta property="og:site_name" content="Example News">
            <meta name="description" content="  A short
              summary &amp; more ">
            <link rel="icon" href="/fav.ico">
            <link rel="apple-touch-icon" href="/touch.png">"""
        val meta = HtmlMeta.parse(html, "https://example.com/a/b")
        assertEquals("Example News", meta.siteName)
        assertEquals("A short summary & more", meta.description)
        assertEquals("https://example.com/touch.png", meta.iconUrl)
    }

    @Test fun iconFallsBackToLinkThenFaviconFile() {
        assertEquals(
            "https://x.com/i/f.png",
            HtmlMeta.parse("""<link rel="shortcut icon" href="i/f.png">""", "https://x.com/").iconUrl,
        )
        assertEquals("https://x.com/favicon.ico", HtmlMeta.parse("<html></html>", "https://x.com/a/b").iconUrl)
    }
}
