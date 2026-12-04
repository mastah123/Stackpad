package com.stackpad.app.domain.link

import java.net.URI

/** What a web page says about itself: its title and a preview picture. */
data class PageMeta(
    val title: String?,
    val imageUrl: String?,
    val description: String? = null,
    val siteName: String? = null,
    /** The site's small icon (touch icon, favicon link, or /favicon.ico). */
    val iconUrl: String? = null,
)

/** Reads the preview title and picture from a page's HTML (Open Graph, Twitter cards, `<title>`). */
object HtmlMeta {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "avif")
    private val metaTag = Regex("<meta\\s[^>]*>", RegexOption.IGNORE_CASE)
    private val attribute = Regex("([a-zA-Z:_-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")
    private val linkTag = Regex("<link\\s[^>]*>", RegexOption.IGNORE_CASE)
    private val titleTag = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /** True when the address itself ends in a picture file name (the query and #fragment are ignored). */
    fun looksLikeImageUrl(url: String): Boolean {
        val path = url.substringBefore('#').substringBefore('?').trimEnd('/')
        return path.substringAfterLast('.', "").lowercase() in imageExtensions
    }

    fun parse(html: String, pageUrl: String): PageMeta {
        val metas = metaTag.findAll(html).map { tag ->
            attribute.findAll(tag.value).associate { it.groupValues[1].lowercase() to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }
        }.toList()
        fun content(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
            metas.firstOrNull { (it["property"] ?: it["name"])?.lowercase() == key }?.get("content")?.let(::decode)?.trim()?.ifEmpty { null }
        }
        val title = content("og:title", "twitter:title")
            ?: titleTag.find(html)?.groupValues?.get(1)?.let(::decode)?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null }
        val description = content("og:description", "twitter:description", "description")?.replace(Regex("\\s+"), " ")
        val siteName = content("og:site_name", "application-name")
        val image = content("og:image", "og:image:url", "twitter:image", "twitter:image:src")?.let { resolve(pageUrl, it) }
        return PageMeta(title, image, description, siteName, icon(html, pageUrl))
    }

    /** The best small icon of the page: an Apple touch icon (a PNG), else a favicon link, else /favicon.ico. */
    private fun icon(html: String, pageUrl: String): String? {
        val links = linkTag.findAll(html).map { tag ->
            attribute.findAll(tag.value).associate { it.groupValues[1].lowercase() to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }
        }.toList()
        fun href(match: (String) -> Boolean): String? =
            links.firstOrNull { match(it["rel"].orEmpty().lowercase()) && !it["href"].isNullOrBlank() }?.get("href")
        val declared = href { "apple-touch-icon" in it } ?: href { it == "icon" || it == "shortcut icon" } ?: href { "icon" in it }
        return (declared ?: "/favicon.ico").let { resolve(pageUrl, decode(it)) }
    }

    /** [reference] (maybe relative) as an absolute http(s) address, or null. */
    fun resolve(base: String, reference: String): String? = runCatching {
        URI(base).resolve(reference.trim().replace(" ", "%20")).toString()
    }.getOrNull()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

    private fun decode(text: String): String = text
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&#x27;", "'")
}
